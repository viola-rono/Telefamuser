-- Telefam PostgreSQL 16+ Security Schema with Encryption at Rest & Row-Level Security (RLS)

CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- Least-privilege runtime database role (never use superuser in application pool)
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'telefam_app') THEN
        CREATE ROLE telefam_app NOINHERIT LOGIN;
    END IF;
END
$$;

CREATE TABLE IF NOT EXISTS users (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    role                    TEXT NOT NULL DEFAULT 'member'
                            CHECK (role IN ('member', 'moderator', 'admin')),
    phone_hmac              BYTEA UNIQUE,
    phone_encrypted         BYTEA,
    email_hmac              BYTEA UNIQUE,
    email_encrypted         BYTEA,
    google_sub_hmac         BYTEA UNIQUE,
    apple_sub_hmac          BYTEA UNIQUE,
    display_name_encrypted  BYTEA,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS user_devices (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id                 UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    stable_device_id_hash   BYTEA NOT NULL,
    platform                TEXT NOT NULL CHECK (platform IN ('android', 'ios', 'ipados', 'watchos')),
    app_version             TEXT NOT NULL DEFAULT '1.0.0',
    is_trusted              BOOLEAN NOT NULL DEFAULT TRUE,
    first_seen_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    revoked_at              TIMESTAMPTZ,
    UNIQUE (user_id, stable_device_id_hash)
);

CREATE TABLE IF NOT EXISTS otp_challenges (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    phone_hmac              BYTEA NOT NULL,
    device_id_hash          BYTEA NOT NULL,
    ip_hmac                 BYTEA NOT NULL,
    otp_hash                BYTEA NOT NULL,
    attempts                INT NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    max_attempts            INT NOT NULL DEFAULT 5,
    expires_at              TIMESTAMPTZ NOT NULL,
    used_at                 TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_otp_challenges_lookup
    ON otp_challenges (phone_hmac, device_id_hash, created_at DESC)
    WHERE used_at IS NULL;

CREATE TABLE IF NOT EXISTS rate_limit_buckets (
    bucket_key              TEXT PRIMARY KEY,
    dimension               TEXT NOT NULL CHECK (dimension IN ('device', 'ip', 'phone')),
    window_start            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    send_count              INT NOT NULL DEFAULT 0,
    last_sent_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    cooldown_until          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    hourly_lock_until       TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_rate_limit_cooldown
    ON rate_limit_buckets (dimension, hourly_lock_until);

CREATE TABLE IF NOT EXISTS user_sessions (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id                 UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    device_id_hash          BYTEA NOT NULL,
    token_family_id         UUID NOT NULL DEFAULT uuid_generate_v4(),
    access_token_hash       BYTEA NOT NULL UNIQUE,
    refresh_token_hash      BYTEA NOT NULL UNIQUE,
    role                    TEXT NOT NULL CHECK (role IN ('member', 'moderator', 'admin')),
    expires_at              TIMESTAMPTZ NOT NULL,
    refresh_expires_at      TIMESTAMPTZ NOT NULL,
    revoked_at              TIMESTAMPTZ,
    revocation_reason       TEXT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_sessions_user_device
    ON user_sessions (user_id, device_id_hash)
    WHERE revoked_at IS NULL;

CREATE TABLE IF NOT EXISTS auth_audit_logs (
    id                      BIGSERIAL PRIMARY KEY,
    event_type              TEXT NOT NULL,
    user_id                 UUID REFERENCES users(id) ON DELETE SET NULL,
    device_id_hash          BYTEA,
    ip_hmac                 BYTEA,
    phone_hmac              BYTEA,
    endpoint                TEXT NOT NULL,
    http_status             INT NOT NULL,
    outcome                 TEXT NOT NULL CHECK (outcome IN ('success', 'denied', 'rate_limited', 'error')),
    detail_encrypted        BYTEA,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_audit_logs_created ON auth_audit_logs (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_user ON auth_audit_logs (user_id, created_at DESC);

-- Prevent tampering with immutable authentication audit log
CREATE OR REPLACE FUNCTION prevent_audit_log_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'auth_audit_logs is append-only';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_audit_immutable ON auth_audit_logs;
CREATE TRIGGER trg_audit_immutable
    BEFORE UPDATE OR DELETE ON auth_audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_audit_log_mutation();

-- Atomic 3-dimensional rate-limit evaluation:
-- 60-second resend cooldown, escalating to 1-hour (3600s) cooldown per device, per IP, and per phone
CREATE OR REPLACE FUNCTION tf_consume_otp_rate_limit(
    p_device_key TEXT,
    p_ip_key TEXT,
    p_phone_key TEXT
)
RETURNS TABLE (
    allowed BOOLEAN,
    in_hourly_cooldown BOOLEAN,
    retry_after_seconds INT
) AS $$
DECLARE
    v_now TIMESTAMPTZ := NOW();
    v_max_lock TIMESTAMPTZ;
    v_max_cd TIMESTAMPTZ;
    v_max_count INT;
    v_key TEXT;
    v_dim TEXT;
BEGIN
    -- Lock all 3 buckets in deterministic key order to avoid deadlocks under high concurrency
    FOR v_key, v_dim IN
        SELECT k, d FROM (VALUES
            (p_device_key, 'device'),
            (p_ip_key, 'ip'),
            (p_phone_key, 'phone')
        ) AS t(k, d) ORDER BY k
    LOOP
        INSERT INTO rate_limit_buckets (bucket_key, dimension, window_start, send_count, last_sent_at, cooldown_until, hourly_lock_until)
        VALUES (v_key, v_dim, v_now, 0, v_now - INTERVAL '2 minutes', v_now - INTERVAL '1 second', NULL)
        ON CONFLICT (bucket_key) DO NOTHING;

        PERFORM 1 FROM rate_limit_buckets WHERE bucket_key = v_key FOR UPDATE;
    END LOOP;

    SELECT
        MAX(hourly_lock_until),
        MAX(cooldown_until),
        MAX(CASE WHEN window_start > v_now - INTERVAL '1 hour' THEN send_count ELSE 0 END)
    INTO v_max_lock, v_max_cd, v_max_count
    FROM rate_limit_buckets
    WHERE bucket_key IN (p_device_key, p_ip_key, p_phone_key);

    IF v_max_lock IS NOT NULL AND v_max_lock > v_now THEN
        RETURN QUERY SELECT FALSE, TRUE, CEIL(EXTRACT(EPOCH FROM (v_max_lock - v_now)))::INT;
        RETURN;
    END IF;

    IF v_max_cd IS NOT NULL AND v_max_cd > v_now THEN
        RETURN QUERY SELECT FALSE, FALSE, CEIL(EXTRACT(EPOCH FROM (v_max_cd - v_now)))::INT;
        RETURN;
    END IF;

    -- Escalate to 1 hour cooldown after 3 sends in 1 hour window
    IF COALESCE(v_max_count, 0) >= 3 THEN
        UPDATE rate_limit_buckets
        SET hourly_lock_until = v_now + INTERVAL '1 hour',
            cooldown_until = v_now + INTERVAL '1 hour',
            last_sent_at = v_now
        WHERE bucket_key IN (p_device_key, p_ip_key, p_phone_key);

        RETURN QUERY SELECT FALSE, TRUE, 3600;
        RETURN;
    END IF;

    UPDATE rate_limit_buckets
    SET window_start = CASE WHEN window_start <= v_now - INTERVAL '1 hour' THEN v_now ELSE window_start END,
        send_count = CASE WHEN window_start <= v_now - INTERVAL '1 hour' THEN 1 ELSE send_count + 1 END,
        last_sent_at = v_now,
        cooldown_until = v_now + INTERVAL '60 seconds',
        hourly_lock_until = NULL
    WHERE bucket_key IN (p_device_key, p_ip_key, p_phone_key);

    RETURN QUERY SELECT TRUE, FALSE, 60;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Enable & Force Row-Level Security (RLS) on all sensitive tables
ALTER TABLE users ENABLE ROW LEVEL SECURITY;
ALTER TABLE users FORCE ROW LEVEL SECURITY;

ALTER TABLE user_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_devices FORCE ROW LEVEL SECURITY;

ALTER TABLE otp_challenges ENABLE ROW LEVEL SECURITY;
ALTER TABLE otp_challenges FORCE ROW LEVEL SECURITY;

ALTER TABLE user_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_sessions FORCE ROW LEVEL SECURITY;

ALTER TABLE auth_audit_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE auth_audit_logs FORCE ROW LEVEL SECURITY;

-- Policies scoped strictly by app.current_user_id, app.current_device_hash, app.current_role
DROP POLICY IF EXISTS users_isolation_policy ON users;
CREATE POLICY users_isolation_policy ON users
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

DROP POLICY IF EXISTS devices_isolation_policy ON user_devices;
CREATE POLICY devices_isolation_policy ON user_devices
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR (
            user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
            AND stable_device_id_hash = decode(NULLIF(current_setting('app.current_device_hash', true), ''), 'hex')
        )
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

DROP POLICY IF EXISTS otp_challenges_policy ON otp_challenges;
CREATE POLICY otp_challenges_policy ON otp_challenges
    USING (current_setting('app.current_role', true) = 'system_auth')
    WITH CHECK (current_setting('app.current_role', true) = 'system_auth');

DROP POLICY IF EXISTS sessions_isolation_policy ON user_sessions;
CREATE POLICY sessions_isolation_policy ON user_sessions
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR (
            user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
            AND device_id_hash = decode(NULLIF(current_setting('app.current_device_hash', true), ''), 'hex')
        )
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR (
            user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
            AND device_id_hash = decode(NULLIF(current_setting('app.current_device_hash', true), ''), 'hex')
        )
    );

DROP POLICY IF EXISTS audit_logs_insert_policy ON auth_audit_logs;
CREATE POLICY audit_logs_insert_policy ON auth_audit_logs
    FOR INSERT
    WITH CHECK (current_setting('app.current_role', true) IN ('system_auth', 'member', 'moderator', 'admin'));

DROP POLICY IF EXISTS audit_logs_select_policy ON auth_audit_logs;
CREATE POLICY audit_logs_select_policy ON auth_audit_logs
    FOR SELECT
    USING (
        current_setting('app.current_role', true) = 'admin'
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

GRANT USAGE ON SCHEMA public TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON users, user_devices, otp_challenges, rate_limit_buckets, user_sessions TO telefam_app;
GRANT SELECT, INSERT ON auth_audit_logs TO telefam_app;
GRANT USAGE, SELECT ON SEQUENCE auth_audit_logs_id_seq TO telefam_app;
GRANT EXECUTE ON FUNCTION tf_consume_otp_rate_limit(TEXT, TEXT, TEXT) TO telefam_app;

-- Profile & Media extensions (Encrypted PII + RLS + 10MB/5-cover constraints)
ALTER TABLE users ADD COLUMN IF NOT EXISTS username TEXT;
ALTER TABLE users ADD COLUMN IF NOT EXISTS bio_encrypted BYTEA;
ALTER TABLE users ADD COLUMN IF NOT EXISTS country_iso TEXT NOT NULL DEFAULT '';
ALTER TABLE users ADD COLUMN IF NOT EXISTS gender TEXT NOT NULL DEFAULT 'prefer_not_to_say';
ALTER TABLE users ADD COLUMN IF NOT EXISTS dob_encrypted BYTEA;
ALTER TABLE users ADD COLUMN IF NOT EXISTS phone_verified BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_media_id UUID;
ALTER TABLE users ADD COLUMN IF NOT EXISTS followers_count INT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN IF NOT EXISTS following_count INT NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX IF NOT EXISTS idx_users_username_lower_unique
    ON users (LOWER(username))
    WHERE username IS NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_gender') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_gender
            CHECK (gender IN ('prefer_not_to_say', 'male', 'female', 'non_binary', 'other'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_username_fmt') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_username_fmt
            CHECK (username IS NULL OR username ~ '^[a-z][a-z0-9_]{3,29}$');
    END IF;
END
$$;

CREATE TABLE IF NOT EXISTS user_media (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id                 UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    media_kind              TEXT NOT NULL CHECK (media_kind IN ('avatar', 'cover')),
    storage_filename        TEXT NOT NULL UNIQUE,
    mime_type               TEXT NOT NULL DEFAULT 'image/jpeg' CHECK (mime_type IN ('image/jpeg', 'image/png', 'image/webp')),
    byte_size               INT NOT NULL CHECK (byte_size > 0 AND byte_size <= 10485760),
    width                   INT NOT NULL CHECK (width > 0 AND width <= 4096),
    height                  INT NOT NULL CHECK (height > 0 AND height <= 4096),
    fingerprint_sha256      TEXT NOT NULL,
    sort_order              INT NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_user_media_owner_kind
    ON user_media (user_id, media_kind, sort_order, created_at);

CREATE OR REPLACE FUNCTION tf_enforce_cover_limit()
RETURNS TRIGGER AS $$
DECLARE
    v_count INT;
BEGIN
    IF NEW.media_kind = 'cover' THEN
        SELECT COUNT(*) INTO v_count
        FROM user_media
        WHERE user_id = NEW.user_id AND media_kind = 'cover';
        IF v_count >= 5 THEN
            RAISE EXCEPTION 'Maximum 5 cover images allowed per user';
        END IF;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_user_media_cover_limit ON user_media;
CREATE TRIGGER trg_user_media_cover_limit
    BEFORE INSERT ON user_media
    FOR EACH ROW EXECUTE FUNCTION tf_enforce_cover_limit();

ALTER TABLE user_media ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_media FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS user_media_isolation_policy ON user_media;
CREATE POLICY user_media_isolation_policy ON user_media
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

GRANT SELECT, INSERT, UPDATE, DELETE ON user_media TO telefam_app;

-- ============================================================================
-- Community Graph, Per-Minute Follow Rate Limiting, Bot Risk Score & Contact Signals
-- ============================================================================

CREATE TABLE IF NOT EXISTS user_follows (
    follower_id             UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    followee_id             UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (follower_id, followee_id),
    CHECK (follower_id <> followee_id)
);

CREATE INDEX IF NOT EXISTS idx_user_follows_followee ON user_follows (followee_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_user_follows_follower ON user_follows (follower_id, created_at DESC);

CREATE OR REPLACE FUNCTION tf_sync_follow_counts()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        UPDATE users SET following_count = following_count + 1, updated_at = NOW() WHERE id = NEW.follower_id;
        UPDATE users SET followers_count = followers_count + 1, updated_at = NOW() WHERE id = NEW.followee_id;
        RETURN NEW;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE users SET following_count = GREATEST(0, following_count - 1), updated_at = NOW() WHERE id = OLD.follower_id;
        UPDATE users SET followers_count = GREATEST(0, followers_count - 1), updated_at = NOW() WHERE id = OLD.followee_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

DROP TRIGGER IF EXISTS trg_user_follows_sync ON user_follows;
CREATE TRIGGER trg_user_follows_sync
    AFTER INSERT OR DELETE ON user_follows
    FOR EACH ROW EXECUTE FUNCTION tf_sync_follow_counts();

ALTER TABLE user_follows ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_follows FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS user_follows_select_policy ON user_follows;
CREATE POLICY user_follows_select_policy ON user_follows
    FOR SELECT
    USING (current_setting('app.current_role', true) IN ('system_auth', 'member', 'moderator', 'admin'));

DROP POLICY IF EXISTS user_follows_write_policy ON user_follows;
CREATE POLICY user_follows_write_policy ON user_follows
    FOR ALL
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR follower_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR follower_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

-- Rolling per-minute follow rate limit & persistent bot behavior risk score
CREATE TABLE IF NOT EXISTS follow_risk_profiles (
    actor_key               TEXT PRIMARY KEY,
    user_id                 UUID REFERENCES users(id) ON DELETE CASCADE,
    device_id_hash          BYTEA,
    minute_window_start     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actions_in_minute       INT NOT NULL DEFAULT 0,
    hour_window_start       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actions_in_hour         INT NOT NULL DEFAULT 0,
    last_action_at          TIMESTAMPTZ NOT NULL DEFAULT NOW() - INTERVAL '5 minutes',
    last_target_id          UUID,
    same_target_toggles     INT NOT NULL DEFAULT 0,
    risk_score              INT NOT NULL DEFAULT 0 CHECK (risk_score >= 0 AND risk_score <= 100),
    blocked_until           TIMESTAMPTZ
);

ALTER TABLE follow_risk_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE follow_risk_profiles FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS follow_risk_policy ON follow_risk_profiles;
CREATE POLICY follow_risk_policy ON follow_risk_profiles
    USING (current_setting('app.current_role', true) IN ('system_auth', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('system_auth', 'admin'));

CREATE OR REPLACE FUNCTION tf_evaluate_follow_action_risk(
    p_user_id UUID,
    p_target_id UUID,
    p_device_hash BYTEA,
    p_ip_hmac BYTEA
)
RETURNS TABLE (
    allowed BOOLEAN,
    risk_score INT,
    retry_after_seconds INT,
    reason TEXT
) AS $$
DECLARE
    v_now TIMESTAMPTZ := NOW();
    v_keys TEXT[] := ARRAY[
        'u:' || p_user_id::TEXT,
        'd:' || encode(p_device_hash, 'hex'),
        'i:' || encode(p_ip_hmac, 'hex')
    ];
    v_key TEXT;
    v_row follow_risk_profiles%ROWTYPE;
    v_next_min INT;
    v_next_hour INT;
    v_next_toggles INT;
    v_delta_sec DOUBLE PRECISION;
    v_idle_mins DOUBLE PRECISION;
    v_score INT;
    v_max_score INT := 0;
    v_max_block TIMESTAMPTZ := NULL;
BEGIN
    FOREACH v_key IN ARRAY v_keys
    LOOP
        INSERT INTO follow_risk_profiles (actor_key, user_id, device_id_hash)
        VALUES (v_key, p_user_id, p_device_hash)
        ON CONFLICT (actor_key) DO NOTHING;

        SELECT * INTO v_row
        FROM follow_risk_profiles
        WHERE actor_key = v_key
        FOR UPDATE;

        IF v_row.blocked_until IS NOT NULL AND v_row.blocked_until > v_now THEN
            RETURN QUERY SELECT FALSE, v_row.risk_score, CEIL(EXTRACT(EPOCH FROM (v_row.blocked_until - v_now)))::INT, 'bot_risk_cooldown';
            RETURN;
        END IF;

        -- Natural cooldown decay when idle
        v_idle_mins := GREATEST(0, EXTRACT(EPOCH FROM (v_now - v_row.last_action_at)) / 60.0);
        v_score := GREATEST(0, v_row.risk_score - FLOOR(v_idle_mins * 5)::INT);

        IF v_row.minute_window_start <= v_now - INTERVAL '60 seconds' THEN
            v_next_min := 1;
            v_row.minute_window_start := v_now;
        ELSE
            v_next_min := v_row.actions_in_minute + 1;
        END IF;

        IF v_row.hour_window_start <= v_now - INTERVAL '1 hour' THEN
            v_next_hour := 1;
            v_row.hour_window_start := v_now;
        ELSE
            v_next_hour := v_row.actions_in_hour + 1;
        END IF;

        v_delta_sec := EXTRACT(EPOCH FROM (v_now - v_row.last_action_at));
        IF v_delta_sec < 0.70 THEN
            v_score := v_score + 25; -- sub-700ms automated burst
        END IF;

        IF v_row.last_target_id = p_target_id AND v_delta_sec < 120.0 THEN
            v_next_toggles := v_row.same_target_toggles + 1;
            IF v_next_toggles >= 3 THEN
                v_score := v_score + 30; -- follow/unfollow churn
            END IF;
        ELSE
            v_next_toggles := 1;
        END IF;

        IF v_next_min > 12 THEN
            v_score := v_score + 45; -- per-minute follow cap exceeded
        END IF;

        IF v_next_hour > 80 THEN
            v_score := v_score + 35;
        END IF;

        v_score := LEAST(100, v_score);
        v_max_score := GREATEST(v_max_score, v_score);

        IF v_next_min > 12 OR v_score >= 70 THEN
            v_max_block := GREATEST(COALESCE(v_max_block, v_now), v_now + INTERVAL '15 minutes');
            UPDATE follow_risk_profiles
            SET minute_window_start = v_row.minute_window_start,
                actions_in_minute = v_next_min,
                hour_window_start = v_row.hour_window_start,
                actions_in_hour = v_next_hour,
                last_action_at = v_now,
                last_target_id = p_target_id,
                same_target_toggles = v_next_toggles,
                risk_score = v_score,
                blocked_until = v_max_block
            WHERE actor_key = v_key;
        ELSE
            UPDATE follow_risk_profiles
            SET minute_window_start = v_row.minute_window_start,
                actions_in_minute = v_next_min,
                hour_window_start = v_row.hour_window_start,
                actions_in_hour = v_next_hour,
                last_action_at = v_now,
                last_target_id = p_target_id,
                same_target_toggles = v_next_toggles,
                risk_score = v_score,
                blocked_until = NULL
            WHERE actor_key = v_key;
        END IF;
    END LOOP;

    IF v_max_block IS NOT NULL THEN
        RETURN QUERY SELECT FALSE, v_max_score, 900, 'rate_limit_or_risk_blocked';
        RETURN;
    END IF;

    RETURN QUERY SELECT TRUE, v_max_score, 0, 'ok';
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Backend-only encrypted/HMAC contact-signal store (email domain, phone prefix cluster, country cluster, shared device peer)
CREATE TABLE IF NOT EXISTS user_contact_signals (
    user_id                 UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    signal_type             TEXT NOT NULL CHECK (signal_type IN ('email_domain', 'phone_prefix', 'country_cluster', 'shared_device_peer')),
    signal_hmac             BYTEA NOT NULL,
    weight                  INT NOT NULL DEFAULT 15,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, signal_type, signal_hmac)
);

CREATE INDEX IF NOT EXISTS idx_contact_signals_lookup
    ON user_contact_signals (signal_type, signal_hmac, user_id);

ALTER TABLE user_contact_signals ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_contact_signals FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS contact_signals_policy ON user_contact_signals;
CREATE POLICY contact_signals_policy ON user_contact_signals
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

-- Community directory + backend-only contact-signal & mutual-graph "may know each other" scoring
-- Never leaks phone, email, DOB, bio, or tokens; users table PII remains protected by RLS.
-- Excludes blocked relationships in both directions.
ALTER TABLE users ADD COLUMN IF NOT EXISTS subscribers_count INT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_show_followers BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_show_following BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_show_subscribers BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE IF NOT EXISTS user_nicknames (
    viewer_id               UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    target_user_id          UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    nickname_encrypted      BYTEA NOT NULL,
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (viewer_id, target_user_id),
    CHECK (viewer_id <> target_user_id)
);

CREATE TABLE IF NOT EXISTS user_blocks (
    blocker_id              UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    blocked_id              UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (blocker_id, blocked_id),
    CHECK (blocker_id <> blocked_id)
);

CREATE INDEX IF NOT EXISTS idx_user_blocks_blocked ON user_blocks (blocked_id, blocker_id);

CREATE TABLE IF NOT EXISTS user_reports (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    reporter_id             UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    reported_user_id        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category                TEXT NOT NULL CHECK (category IN ('spam', 'harassment', 'impersonation', 'inappropriate', 'scam', 'other')),
    details_encrypted       BYTEA,
    status                  TEXT NOT NULL DEFAULT 'submitted' CHECK (status IN ('submitted', 'reviewing', 'resolved')),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (reporter_id <> reported_user_id)
);

CREATE INDEX IF NOT EXISTS idx_user_reports_reporter ON user_reports (reporter_id, created_at DESC);

CREATE OR REPLACE FUNCTION tf_cleanup_relationships_on_block()
RETURNS TRIGGER AS $$
BEGIN
    DELETE FROM user_follows
    WHERE (follower_id = NEW.blocker_id AND followee_id = NEW.blocked_id)
       OR (follower_id = NEW.blocked_id AND followee_id = NEW.blocker_id);

    DELETE FROM user_nicknames
    WHERE (viewer_id = NEW.blocker_id AND target_user_id = NEW.blocked_id)
       OR (viewer_id = NEW.blocked_id AND target_user_id = NEW.blocker_id);
    RETURN NEW;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

DROP TRIGGER IF EXISTS trg_user_blocks_cleanup ON user_blocks;
CREATE TRIGGER trg_user_blocks_cleanup
    AFTER INSERT ON user_blocks
    FOR EACH ROW EXECUTE FUNCTION tf_cleanup_relationships_on_block();

ALTER TABLE user_nicknames ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_nicknames FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS user_nicknames_policy ON user_nicknames;
CREATE POLICY user_nicknames_policy ON user_nicknames
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR viewer_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR viewer_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

ALTER TABLE user_blocks ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_blocks FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS user_blocks_policy ON user_blocks;
CREATE POLICY user_blocks_policy ON user_blocks
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR blocker_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR blocker_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

ALTER TABLE user_reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_reports FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS user_reports_policy ON user_reports;
CREATE POLICY user_reports_policy ON user_reports
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'moderator', 'admin')
        OR reporter_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR reporter_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

CREATE OR REPLACE FUNCTION tf_list_community_members(
    p_viewer_id UUID,
    p_tab TEXT,
    p_query TEXT,
    p_sort TEXT,
    p_enc_key TEXT,
    p_limit INT,
    p_offset INT
)
RETURNS TABLE (
    user_id TEXT,
    display_name TEXT,
    username TEXT,
    avatar_media_id TEXT,
    i_follow BOOLEAN,
    follows_me BOOLEAN,
    suggestion_score INT
) AS $$
DECLARE
    v_clean_tab TEXT := LOWER(COALESCE(p_tab, 'all'));
    v_clean_sort TEXT := LOWER(COALESCE(p_sort, 'default'));
    v_clean_query TEXT := TRIM(COALESCE(p_query, ''));
    v_limit INT := GREATEST(1, LEAST(COALESCE(p_limit, 60), 120));
    v_offset INT := GREATEST(0, COALESCE(p_offset, 0));
BEGIN
    RETURN QUERY
    WITH viewer_signals AS (
        SELECT signal_type, signal_hmac, weight
        FROM user_contact_signals cs
        WHERE cs.user_id = p_viewer_id
    ),
    viewer_following AS (
        SELECT followee_id FROM user_follows WHERE follower_id = p_viewer_id
    ),
    viewer_followers AS (
        SELECT follower_id FROM user_follows WHERE followee_id = p_viewer_id
    )
    SELECT
        u.id::TEXT AS user_id,
        COALESCE(NULLIF(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), ''), 'telefamuser') AS display_name,
        COALESCE(NULLIF(u.username, ''), 'telefamuser') AS username,
        COALESCE(u.avatar_media_id::TEXT, '') AS avatar_media_id,
        EXISTS(SELECT 1 FROM viewer_following vf WHERE vf.followee_id = u.id) AS i_follow,
        EXISTS(SELECT 1 FROM viewer_followers vfr WHERE vfr.follower_id = u.id) AS follows_me,
        (
            COALESCE((
                SELECT SUM(LEAST(vs.weight, cs.weight))::INT
                FROM user_contact_signals cs
                JOIN viewer_signals vs
                  ON vs.signal_type = cs.signal_type
                 AND vs.signal_hmac = cs.signal_hmac
                WHERE cs.user_id = u.id
            ), 0)
            + COALESCE((
                SELECT COUNT(*)::INT * 35
                FROM user_follows f1
                JOIN viewer_following vf ON vf.followee_id = f1.follower_id
                WHERE f1.followee_id = u.id
            ), 0)
            + CASE WHEN EXISTS(SELECT 1 FROM viewer_followers vfr WHERE vfr.follower_id = u.id) THEN 25 ELSE 0 END
        ) AS suggestion_score
    FROM users u
    WHERE u.is_active = TRUE
      AND u.id <> p_viewer_id
      AND NOT EXISTS (
          SELECT 1 FROM user_blocks b
          WHERE (b.blocker_id = p_viewer_id AND b.blocked_id = u.id)
             OR (b.blocker_id = u.id AND b.blocked_id = p_viewer_id)
      )
      AND (
          v_clean_tab = 'all'
          OR (v_clean_tab = 'followers' AND EXISTS(SELECT 1 FROM viewer_followers vfr WHERE vfr.follower_id = u.id))
          OR (v_clean_tab = 'following' AND EXISTS(SELECT 1 FROM viewer_following vf WHERE vf.followee_id = u.id))
      )
      AND (
          v_clean_query = ''
          OR COALESCE(u.username, '') ILIKE '%' || v_clean_query || '%'
          OR COALESCE(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), '') ILIKE '%' || v_clean_query || '%'
      )
    ORDER BY
        CASE WHEN v_clean_sort = 'suggested' THEN 0 ELSE 1 END,
        CASE WHEN v_clean_sort IN ('default', 'suggested') THEN
            (
                COALESCE((
                    SELECT SUM(LEAST(vs.weight, cs.weight))::INT
                    FROM user_contact_signals cs
                    JOIN viewer_signals vs
                      ON vs.signal_type = cs.signal_type
                     AND vs.signal_hmac = cs.signal_hmac
                    WHERE cs.user_id = u.id
                ), 0)
                + COALESCE((
                    SELECT COUNT(*)::INT * 35
                    FROM user_follows f1
                    JOIN viewer_following vf ON vf.followee_id = f1.follower_id
                    WHERE f1.followee_id = u.id
                ), 0)
                + CASE WHEN EXISTS(SELECT 1 FROM viewer_followers vfr WHERE vfr.follower_id = u.id) THEN 25 ELSE 0 END
            )
        ELSE 0 END DESC,
        CASE WHEN v_clean_sort = 'followers' THEN u.followers_count ELSE 0 END DESC,
        u.created_at DESC
    LIMIT v_limit
    OFFSET v_offset;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Secure Public Profile Lookup (by UUID or @username; enforces bidirectional block hiding)
CREATE OR REPLACE FUNCTION tf_get_public_profile(
    p_viewer_id UUID,
    p_target_lookup TEXT,
    p_enc_key TEXT
)
RETURNS TABLE (
    user_id TEXT,
    display_name TEXT,
    username TEXT,
    custom_nickname TEXT,
    bio TEXT,
    country_iso TEXT,
    avatar_media_id TEXT,
    followers_count INT,
    following_count INT,
    subscribers_count INT,
    privacy_show_followers BOOLEAN,
    privacy_show_following BOOLEAN,
    privacy_show_subscribers BOOLEAN,
    i_follow BOOLEAN,
    follows_me BOOLEAN,
    is_self BOOLEAN
) AS $$
DECLARE
    v_clean TEXT := TRIM(BOTH '@' FROM TRIM(COALESCE(p_target_lookup, '')));
    v_target_uuid UUID := NULL;
BEGIN
    IF v_clean = '' THEN
        RETURN;
    END IF;
    IF v_clean ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' THEN
        v_target_uuid := v_clean::UUID;
    END IF;

    RETURN QUERY
    SELECT
        u.id::TEXT AS user_id,
        COALESCE(NULLIF(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), ''), 'telefamuser') AS display_name,
        COALESCE(NULLIF(u.username, ''), 'telefamuser') AS username,
        COALESCE((
            SELECT pgp_sym_decrypt(n.nickname_encrypted, p_enc_key)
            FROM user_nicknames n
            WHERE n.viewer_id = p_viewer_id AND n.target_user_id = u.id
        ), '') AS custom_nickname,
        COALESCE(pgp_sym_decrypt(u.bio_encrypted, p_enc_key), '') AS bio,
        COALESCE(u.country_iso, '') AS country_iso,
        COALESCE(u.avatar_media_id::TEXT, '') AS avatar_media_id,
        u.followers_count,
        u.following_count,
        u.subscribers_count,
        u.privacy_show_followers,
        u.privacy_show_following,
        u.privacy_show_subscribers,
        EXISTS(SELECT 1 FROM user_follows f WHERE f.follower_id = p_viewer_id AND f.followee_id = u.id) AS i_follow,
        EXISTS(SELECT 1 FROM user_follows f WHERE f.follower_id = u.id AND f.followee_id = p_viewer_id) AS follows_me,
        (u.id = p_viewer_id) AS is_self
    FROM users u
    WHERE u.is_active = TRUE
      AND (
          (v_target_uuid IS NOT NULL AND u.id = v_target_uuid)
          OR (v_target_uuid IS NULL AND LOWER(u.username) = LOWER(v_clean))
      )
      AND NOT EXISTS (
          SELECT 1 FROM user_blocks b
          WHERE (b.blocker_id = p_viewer_id AND b.blocked_id = u.id)
             OR (b.blocker_id = u.id AND b.blocked_id = p_viewer_id)
      )
    LIMIT 1;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Privacy-enforced Followers / Following / Subscribers List
CREATE OR REPLACE FUNCTION tf_list_profile_connections(
    p_viewer_id UUID,
    p_target_user_id UUID,
    p_kind TEXT,
    p_enc_key TEXT,
    p_limit INT,
    p_offset INT
)
RETURNS TABLE (
    access_allowed BOOLEAN,
    user_id TEXT,
    display_name TEXT,
    username TEXT,
    avatar_media_id TEXT,
    i_follow BOOLEAN,
    follows_me BOOLEAN
) AS $$
DECLARE
    v_kind TEXT := LOWER(COALESCE(p_kind, 'followers'));
    v_show_followers BOOLEAN;
    v_show_following BOOLEAN;
    v_show_subscribers BOOLEAN;
    v_allowed BOOLEAN := FALSE;
    v_limit INT := GREATEST(1, LEAST(COALESCE(p_limit, 60), 120));
    v_offset INT := GREATEST(0, COALESCE(p_offset, 0));
BEGIN
    IF EXISTS (
        SELECT 1 FROM user_blocks b
        WHERE (b.blocker_id = p_viewer_id AND b.blocked_id = p_target_user_id)
           OR (b.blocker_id = p_target_user_id AND b.blocked_id = p_viewer_id)
    ) THEN
        RETURN QUERY SELECT FALSE, ''::TEXT, ''::TEXT, ''::TEXT, ''::TEXT, FALSE, FALSE;
        RETURN;
    END IF;

    SELECT u.privacy_show_followers, u.privacy_show_following, u.privacy_show_subscribers
    INTO v_show_followers, v_show_following, v_show_subscribers
    FROM users u
    WHERE u.id = p_target_user_id AND u.is_active = TRUE;

    IF NOT FOUND THEN
        RETURN QUERY SELECT FALSE, ''::TEXT, ''::TEXT, ''::TEXT, ''::TEXT, FALSE, FALSE;
        RETURN;
    END IF;

    IF p_viewer_id = p_target_user_id THEN
        v_allowed := TRUE;
    ELSIF v_kind = 'followers' THEN
        v_allowed := COALESCE(v_show_followers, TRUE);
    ELSIF v_kind = 'following' THEN
        v_allowed := COALESCE(v_show_following, TRUE);
    ELSIF v_kind = 'subscribers' THEN
        v_allowed := COALESCE(v_show_subscribers, TRUE);
    END IF;

    IF NOT v_allowed THEN
        RETURN QUERY SELECT FALSE, ''::TEXT, ''::TEXT, ''::TEXT, ''::TEXT, FALSE, FALSE;
        RETURN;
    END IF;

    IF v_kind = 'followers' THEN
        RETURN QUERY
        SELECT
            TRUE,
            u.id::TEXT,
            COALESCE(NULLIF(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), ''), 'telefamuser'),
            COALESCE(NULLIF(u.username, ''), 'telefamuser'),
            COALESCE(u.avatar_media_id::TEXT, ''),
            EXISTS(SELECT 1 FROM user_follows f1 WHERE f1.follower_id = p_viewer_id AND f1.followee_id = u.id),
            EXISTS(SELECT 1 FROM user_follows f2 WHERE f2.follower_id = u.id AND f2.followee_id = p_viewer_id)
        FROM user_follows uf
        JOIN users u ON u.id = uf.follower_id
        WHERE uf.followee_id = p_target_user_id
          AND u.is_active = TRUE
          AND NOT EXISTS (
              SELECT 1 FROM user_blocks b
              WHERE (b.blocker_id = p_viewer_id AND b.blocked_id = u.id)
                 OR (b.blocker_id = u.id AND b.blocked_id = p_viewer_id)
          )
        ORDER BY uf.created_at DESC
        LIMIT v_limit OFFSET v_offset;
    ELSIF v_kind = 'following' THEN
        RETURN QUERY
        SELECT
            TRUE,
            u.id::TEXT,
            COALESCE(NULLIF(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), ''), 'telefamuser'),
            COALESCE(NULLIF(u.username, ''), 'telefamuser'),
            COALESCE(u.avatar_media_id::TEXT, ''),
            EXISTS(SELECT 1 FROM user_follows f1 WHERE f1.follower_id = p_viewer_id AND f1.followee_id = u.id),
            EXISTS(SELECT 1 FROM user_follows f2 WHERE f2.follower_id = u.id AND f2.followee_id = p_viewer_id)
        FROM user_follows uf
        JOIN users u ON u.id = uf.followee_id
        WHERE uf.follower_id = p_target_user_id
          AND u.is_active = TRUE
          AND NOT EXISTS (
              SELECT 1 FROM user_blocks b
              WHERE (b.blocker_id = p_viewer_id AND b.blocked_id = u.id)
                 OR (b.blocker_id = u.id AND b.blocked_id = p_viewer_id)
          )
        ORDER BY uf.created_at DESC
        LIMIT v_limit OFFSET v_offset;
    END IF;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Minimal non-PII public preview for https://telefam.dev/@username deep-link web redirect page
CREATE OR REPLACE FUNCTION tf_get_web_profile_preview(
    p_username TEXT,
    p_enc_key TEXT
)
RETURNS TABLE (
    display_name TEXT,
    username TEXT,
    bio TEXT
) AS $$
DECLARE
    v_handle TEXT := LOWER(TRIM(BOTH '@' FROM TRIM(COALESCE(p_username, ''))));
BEGIN
    IF v_handle = '' THEN
        RETURN;
    END IF;
    RETURN QUERY
    SELECT
        COALESCE(NULLIF(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), ''), 'telefamuser'),
        COALESCE(NULLIF(u.username, ''), v_handle),
        COALESCE(pgp_sym_decrypt(u.bio_encrypted, p_enc_key), '')
    FROM users u
    WHERE u.is_active = TRUE AND LOWER(u.username) = v_handle
    LIMIT 1;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Allow authenticated non-blocked members to read profile avatars & covers safely
DROP POLICY IF EXISTS user_media_isolation_policy ON user_media;
CREATE POLICY user_media_isolation_policy ON user_media
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
        OR (
            media_kind IN ('avatar', 'cover')
            AND current_setting('app.current_role', true) IN ('member', 'moderator')
            AND NOT EXISTS (
                SELECT 1 FROM user_blocks b
                WHERE (b.blocker_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID AND b.blocked_id = user_media.user_id)
                   OR (b.blocker_id = user_media.user_id AND b.blocked_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID)
            )
        )
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

GRANT SELECT, INSERT, DELETE ON user_follows TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON user_contact_signals TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON user_nicknames TO telefam_app;
GRANT SELECT, INSERT, DELETE ON user_blocks TO telefam_app;
GRANT SELECT, INSERT ON user_reports TO telefam_app;
GRANT EXECUTE ON FUNCTION tf_evaluate_follow_action_risk(UUID, UUID, BYTEA, BYTEA) TO telefam_app;
GRANT EXECUTE ON FUNCTION tf_list_community_members(UUID, TEXT, TEXT, TEXT, TEXT, INT, INT) TO telefam_app;
GRANT EXECUTE ON FUNCTION tf_get_public_profile(UUID, TEXT, TEXT) TO telefam_app;
GRANT EXECUTE ON FUNCTION tf_list_profile_connections(UUID, UUID, TEXT, TEXT, INT, INT) TO telefam_app;
GRANT EXECUTE ON FUNCTION tf_get_web_profile_preview(TEXT, TEXT) TO telefam_app;

-- ============================================================================
-- Settings, Granular Privacy & Security Controls, Notifications, Preferences,
-- Support Tickets (RLS), and 30-Day Account Deletion + Recovery
-- ============================================================================

ALTER TABLE users ADD COLUMN IF NOT EXISTS auth_method TEXT NOT NULL DEFAULT 'phone';
ALTER TABLE users ADD COLUMN IF NOT EXISTS private_account BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_view_profile TEXT NOT NULL DEFAULT 'anyone';
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_message_request TEXT NOT NULL DEFAULT 'anyone';
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_copy_messages TEXT NOT NULL DEFAULT 'anyone';
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_download_media TEXT NOT NULL DEFAULT 'anyone';
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_forward_messages TEXT NOT NULL DEFAULT 'anyone';
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_screenshot_chats TEXT NOT NULL DEFAULT 'anyone';
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_followers_scope TEXT NOT NULL DEFAULT 'anyone';
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_following_scope TEXT NOT NULL DEFAULT 'anyone';
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_subscribers_scope TEXT NOT NULL DEFAULT 'anyone';
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_online_indicator BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_typing_indicator BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_last_seen TEXT NOT NULL DEFAULT 'anyone';
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_read_receipts BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_delivery_status BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS notif_push BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS notif_email BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS notif_sms BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS pref_suggested_content BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS pref_language TEXT NOT NULL DEFAULT 'en';
ALTER TABLE users ADD COLUMN IF NOT EXISTS pref_video_quality TEXT NOT NULL DEFAULT 'auto';
ALTER TABLE users ADD COLUMN IF NOT EXISTS deleted_requested_at TIMESTAMPTZ;
ALTER TABLE users ADD COLUMN IF NOT EXISTS scheduled_purge_at TIMESTAMPTZ;
ALTER TABLE users ADD COLUMN IF NOT EXISTS deletion_reason_encrypted BYTEA;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_auth_method') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_auth_method CHECK (auth_method IN ('phone', 'google', 'apple'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_priv_view') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_priv_view CHECK (privacy_view_profile IN ('anyone', 'friends', 'nobody'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_priv_msg_req') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_priv_msg_req CHECK (privacy_message_request IN ('anyone', 'friends', 'nobody'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_priv_copy_msg') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_priv_copy_msg CHECK (privacy_copy_messages IN ('anyone', 'friends', 'nobody'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_priv_dl_media') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_priv_dl_media CHECK (privacy_download_media IN ('anyone', 'friends', 'nobody'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_priv_fwd_msg') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_priv_fwd_msg CHECK (privacy_forward_messages IN ('anyone', 'friends', 'nobody'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_priv_shot') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_priv_shot CHECK (privacy_screenshot_chats IN ('anyone', 'nobody'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_priv_followers_s') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_priv_followers_s CHECK (privacy_followers_scope IN ('anyone', 'friends', 'nobody'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_priv_following_s') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_priv_following_s CHECK (privacy_following_scope IN ('anyone', 'friends', 'nobody'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_priv_subs_s') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_priv_subs_s CHECK (privacy_subscribers_scope IN ('anyone', 'friends', 'nobody'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_priv_last_seen') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_priv_last_seen CHECK (privacy_last_seen IN ('anyone', 'friends', 'nobody'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_pref_video_q') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_pref_video_q CHECK (pref_video_quality IN ('auto', 'high', 'data_saver'));
    END IF;
END
$$;

CREATE INDEX IF NOT EXISTS idx_users_scheduled_purge
    ON users (scheduled_purge_at)
    WHERE deleted_requested_at IS NOT NULL;

CREATE TABLE IF NOT EXISTS support_tickets (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id                 UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    kind                    TEXT NOT NULL CHECK (kind IN ('help', 'problem')),
    category                TEXT NOT NULL CHECK (category IN ('bug', 'account', 'privacy', 'safety', 'performance', 'feedback', 'other')),
    subject_encrypted       BYTEA NOT NULL,
    details_encrypted       BYTEA NOT NULL,
    status                  TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'in_review', 'resolved')),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_support_tickets_user ON support_tickets (user_id, created_at DESC);

ALTER TABLE support_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE support_tickets FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS support_tickets_isolation_policy ON support_tickets;
CREATE POLICY support_tickets_isolation_policy ON support_tickets
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'moderator', 'admin')
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

GRANT SELECT, INSERT, UPDATE ON support_tickets TO telefam_app;

-- Helper for evaluating 'anyone' | 'friends' | 'nobody' scopes with RLS bypass-free accuracy
CREATE OR REPLACE FUNCTION tf_is_scope_allowed(
    p_viewer_id UUID,
    p_owner_id UUID,
    p_scope TEXT
) RETURNS BOOLEAN AS $$
BEGIN
    IF p_viewer_id = p_owner_id THEN
        RETURN TRUE;
    END IF;
    IF p_scope = 'anyone' THEN
        RETURN TRUE;
    ELSIF p_scope = 'friends' THEN
        RETURN EXISTS(SELECT 1 FROM user_follows WHERE follower_id = p_viewer_id AND followee_id = p_owner_id)
           AND EXISTS(SELECT 1 FROM user_follows WHERE follower_id = p_owner_id AND followee_id = p_viewer_id);
    ELSE
        RETURN FALSE;
    END IF;
END;
$$ LANGUAGE plpgsql STABLE SECURITY DEFINER;

-- Enforce deleted_requested_at IS NULL in community directory
CREATE OR REPLACE FUNCTION tf_list_community_members(
    p_viewer_id UUID,
    p_tab TEXT,
    p_query TEXT,
    p_sort TEXT,
    p_enc_key TEXT,
    p_limit INT,
    p_offset INT
)
RETURNS TABLE (
    user_id TEXT,
    display_name TEXT,
    username TEXT,
    avatar_media_id TEXT,
    i_follow BOOLEAN,
    follows_me BOOLEAN,
    suggestion_score INT
) AS $$
DECLARE
    v_clean_tab TEXT := LOWER(COALESCE(p_tab, 'all'));
    v_clean_sort TEXT := LOWER(COALESCE(p_sort, 'default'));
    v_clean_query TEXT := TRIM(COALESCE(p_query, ''));
    v_limit INT := GREATEST(1, LEAST(COALESCE(p_limit, 60), 120));
    v_offset INT := GREATEST(0, COALESCE(p_offset, 0));
BEGIN
    RETURN QUERY
    WITH viewer_signals AS (
        SELECT signal_type, signal_hmac, weight
        FROM user_contact_signals cs
        WHERE cs.user_id = p_viewer_id
    ),
    viewer_following AS (
        SELECT followee_id FROM user_follows WHERE follower_id = p_viewer_id
    ),
    viewer_followers AS (
        SELECT follower_id FROM user_follows WHERE followee_id = p_viewer_id
    )
    SELECT
        u.id::TEXT AS user_id,
        COALESCE(NULLIF(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), ''), 'telefamuser') AS display_name,
        COALESCE(NULLIF(u.username, ''), 'telefamuser') AS username,
        COALESCE(u.avatar_media_id::TEXT, '') AS avatar_media_id,
        EXISTS(SELECT 1 FROM viewer_following vf WHERE vf.followee_id = u.id) AS i_follow,
        EXISTS(SELECT 1 FROM viewer_followers vfr WHERE vfr.follower_id = u.id) AS follows_me,
        (
            COALESCE((
                SELECT SUM(LEAST(vs.weight, cs.weight))::INT
                FROM user_contact_signals cs
                JOIN viewer_signals vs
                  ON vs.signal_type = cs.signal_type
                 AND vs.signal_hmac = cs.signal_hmac
                WHERE cs.user_id = u.id
            ), 0)
            + COALESCE((
                SELECT COUNT(*)::INT * 35
                FROM user_follows f1
                JOIN viewer_following vf ON vf.followee_id = f1.follower_id
                WHERE f1.followee_id = u.id
            ), 0)
            + CASE WHEN EXISTS(SELECT 1 FROM viewer_followers vfr WHERE vfr.follower_id = u.id) THEN 25 ELSE 0 END
        ) AS suggestion_score
    FROM users u
    WHERE u.is_active = TRUE
      AND u.deleted_requested_at IS NULL
      AND u.id <> p_viewer_id
      AND NOT EXISTS (
          SELECT 1 FROM user_blocks b
          WHERE (b.blocker_id = p_viewer_id AND b.blocked_id = u.id)
             OR (b.blocker_id = u.id AND b.blocked_id = p_viewer_id)
      )
      AND (
          v_clean_tab = 'all'
          OR (v_clean_tab = 'followers' AND EXISTS(SELECT 1 FROM viewer_followers vfr WHERE vfr.follower_id = u.id))
          OR (v_clean_tab = 'following' AND EXISTS(SELECT 1 FROM viewer_following vf WHERE vf.followee_id = u.id))
      )
      AND (
          v_clean_query = ''
          OR COALESCE(u.username, '') ILIKE '%' || v_clean_query || '%'
          OR COALESCE(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), '') ILIKE '%' || v_clean_query || '%'
      )
    ORDER BY
        CASE WHEN v_clean_sort = 'suggested' THEN 0 ELSE 1 END,
        CASE WHEN v_clean_sort IN ('default', 'suggested') THEN
            (
                COALESCE((
                    SELECT SUM(LEAST(vs.weight, cs.weight))::INT
                    FROM user_contact_signals cs
                    JOIN viewer_signals vs
                      ON vs.signal_type = cs.signal_type
                     AND vs.signal_hmac = cs.signal_hmac
                    WHERE cs.user_id = u.id
                ), 0)
                + COALESCE((
                    SELECT COUNT(*)::INT * 35
                    FROM user_follows f1
                    JOIN viewer_following vf ON vf.followee_id = f1.follower_id
                    WHERE f1.followee_id = u.id
                ), 0)
                + CASE WHEN EXISTS(SELECT 1 FROM viewer_followers vfr WHERE vfr.follower_id = u.id) THEN 25 ELSE 0 END
            )
        ELSE 0 END DESC,
        CASE WHEN v_clean_sort = 'followers' THEN u.followers_count ELSE 0 END DESC,
        u.created_at DESC
    LIMIT v_limit
    OFFSET v_offset;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Enforce deleted_requested_at IS NULL + private_account + privacy scopes on Public Profile
CREATE OR REPLACE FUNCTION tf_get_public_profile(
    p_viewer_id UUID,
    p_target_lookup TEXT,
    p_enc_key TEXT
)
RETURNS TABLE (
    user_id TEXT,
    display_name TEXT,
    username TEXT,
    custom_nickname TEXT,
    bio TEXT,
    country_iso TEXT,
    avatar_media_id TEXT,
    followers_count INT,
    following_count INT,
    subscribers_count INT,
    privacy_show_followers BOOLEAN,
    privacy_show_following BOOLEAN,
    privacy_show_subscribers BOOLEAN,
    i_follow BOOLEAN,
    follows_me BOOLEAN,
    is_self BOOLEAN
) AS $$
DECLARE
    v_clean TEXT := TRIM(BOTH '@' FROM TRIM(COALESCE(p_target_lookup, '')));
    v_target_uuid UUID := NULL;
BEGIN
    IF v_clean = '' THEN
        RETURN;
    END IF;
    IF v_clean ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' THEN
        v_target_uuid := v_clean::UUID;
    END IF;

    RETURN QUERY
    SELECT
        u.id::TEXT AS user_id,
        COALESCE(NULLIF(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), ''), 'telefamuser') AS display_name,
        COALESCE(NULLIF(u.username, ''), 'telefamuser') AS username,
        COALESCE((
            SELECT pgp_sym_decrypt(n.nickname_encrypted, p_enc_key)
            FROM user_nicknames n
            WHERE n.viewer_id = p_viewer_id AND n.target_user_id = u.id
        ), '') AS custom_nickname,
        CASE WHEN (u.id = p_viewer_id OR (NOT u.private_account AND tf_is_scope_allowed(p_viewer_id, u.id, u.privacy_view_profile))
                   OR tf_is_scope_allowed(p_viewer_id, u.id, 'friends'))
             THEN COALESCE(pgp_sym_decrypt(u.bio_encrypted, p_enc_key), '')
             ELSE '' END AS bio,
        COALESCE(u.country_iso, '') AS country_iso,
        COALESCE(u.avatar_media_id::TEXT, '') AS avatar_media_id,
        u.followers_count,
        u.following_count,
        u.subscribers_count,
        (u.privacy_show_followers AND tf_is_scope_allowed(p_viewer_id, u.id, u.privacy_followers_scope)
         AND (u.id = p_viewer_id OR NOT u.private_account OR tf_is_scope_allowed(p_viewer_id, u.id, 'friends'))) AS privacy_show_followers,
        (u.privacy_show_following AND tf_is_scope_allowed(p_viewer_id, u.id, u.privacy_following_scope)
         AND (u.id = p_viewer_id OR NOT u.private_account OR tf_is_scope_allowed(p_viewer_id, u.id, 'friends'))) AS privacy_show_following,
        (u.privacy_show_subscribers AND tf_is_scope_allowed(p_viewer_id, u.id, u.privacy_subscribers_scope)
         AND (u.id = p_viewer_id OR NOT u.private_account OR tf_is_scope_allowed(p_viewer_id, u.id, 'friends'))) AS privacy_show_subscribers,
        EXISTS(SELECT 1 FROM user_follows f WHERE f.follower_id = p_viewer_id AND f.followee_id = u.id) AS i_follow,
        EXISTS(SELECT 1 FROM user_follows f WHERE f.follower_id = u.id AND f.followee_id = p_viewer_id) AS follows_me,
        (u.id = p_viewer_id) AS is_self
    FROM users u
    WHERE u.is_active = TRUE
      AND u.deleted_requested_at IS NULL
      AND (
          (v_target_uuid IS NOT NULL AND u.id = v_target_uuid)
          OR (v_target_uuid IS NULL AND LOWER(u.username) = LOWER(v_clean))
      )
      AND (
          u.id = p_viewer_id
          OR u.privacy_view_profile <> 'nobody'
      )
      AND NOT EXISTS (
          SELECT 1 FROM user_blocks b
          WHERE (b.blocker_id = p_viewer_id AND b.blocked_id = u.id)
             OR (b.blocker_id = u.id AND b.blocked_id = p_viewer_id)
      )
    LIMIT 1;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Enforce friends/nobody/private_account on connection lists
CREATE OR REPLACE FUNCTION tf_list_profile_connections(
    p_viewer_id UUID,
    p_target_user_id UUID,
    p_kind TEXT,
    p_enc_key TEXT,
    p_limit INT,
    p_offset INT
)
RETURNS TABLE (
    access_allowed BOOLEAN,
    user_id TEXT,
    display_name TEXT,
    username TEXT,
    avatar_media_id TEXT,
    i_follow BOOLEAN,
    follows_me BOOLEAN
) AS $$
DECLARE
    v_kind TEXT := LOWER(COALESCE(p_kind, 'followers'));
    v_show_followers BOOLEAN;
    v_show_following BOOLEAN;
    v_show_subscribers BOOLEAN;
    v_followers_scope TEXT;
    v_following_scope TEXT;
    v_subscribers_scope TEXT;
    v_private BOOLEAN;
    v_allowed BOOLEAN := FALSE;
    v_limit INT := GREATEST(1, LEAST(COALESCE(p_limit, 60), 120));
    v_offset INT := GREATEST(0, COALESCE(p_offset, 0));
BEGIN
    IF EXISTS (
        SELECT 1 FROM user_blocks b
        WHERE (b.blocker_id = p_viewer_id AND b.blocked_id = p_target_user_id)
           OR (b.blocker_id = p_target_user_id AND b.blocked_id = p_viewer_id)
    ) THEN
        RETURN QUERY SELECT FALSE, ''::TEXT, ''::TEXT, ''::TEXT, ''::TEXT, FALSE, FALSE;
        RETURN;
    END IF;

    SELECT u.privacy_show_followers, u.privacy_show_following, u.privacy_show_subscribers,
           u.privacy_followers_scope, u.privacy_following_scope, u.privacy_subscribers_scope,
           u.private_account
    INTO v_show_followers, v_show_following, v_show_subscribers,
         v_followers_scope, v_following_scope, v_subscribers_scope, v_private
    FROM users u
    WHERE u.id = p_target_user_id AND u.is_active = TRUE AND u.deleted_requested_at IS NULL;

    IF NOT FOUND THEN
        RETURN QUERY SELECT FALSE, ''::TEXT, ''::TEXT, ''::TEXT, ''::TEXT, FALSE, FALSE;
        RETURN;
    END IF;

    IF p_viewer_id = p_target_user_id THEN
        v_allowed := TRUE;
    ELSIF v_private AND NOT tf_is_scope_allowed(p_viewer_id, p_target_user_id, 'friends') THEN
        v_allowed := FALSE;
    ELSIF v_kind = 'followers' THEN
        v_allowed := COALESCE(v_show_followers, TRUE) AND tf_is_scope_allowed(p_viewer_id, p_target_user_id, COALESCE(v_followers_scope, 'anyone'));
    ELSIF v_kind = 'following' THEN
        v_allowed := COALESCE(v_show_following, TRUE) AND tf_is_scope_allowed(p_viewer_id, p_target_user_id, COALESCE(v_following_scope, 'anyone'));
    ELSIF v_kind = 'subscribers' THEN
        v_allowed := COALESCE(v_show_subscribers, TRUE) AND tf_is_scope_allowed(p_viewer_id, p_target_user_id, COALESCE(v_subscribers_scope, 'anyone'));
    END IF;

    IF NOT v_allowed THEN
        RETURN QUERY SELECT FALSE, ''::TEXT, ''::TEXT, ''::TEXT, ''::TEXT, FALSE, FALSE;
        RETURN;
    END IF;

    IF v_kind = 'followers' THEN
        RETURN QUERY
        SELECT
            TRUE,
            u.id::TEXT,
            COALESCE(NULLIF(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), ''), 'telefamuser'),
            COALESCE(NULLIF(u.username, ''), 'telefamuser'),
            COALESCE(u.avatar_media_id::TEXT, ''),
            EXISTS(SELECT 1 FROM user_follows f1 WHERE f1.follower_id = p_viewer_id AND f1.followee_id = u.id),
            EXISTS(SELECT 1 FROM user_follows f2 WHERE f2.follower_id = u.id AND f2.followee_id = p_viewer_id)
        FROM user_follows uf
        JOIN users u ON u.id = uf.follower_id
        WHERE uf.followee_id = p_target_user_id
          AND u.is_active = TRUE
          AND u.deleted_requested_at IS NULL
          AND NOT EXISTS (
              SELECT 1 FROM user_blocks b
              WHERE (b.blocker_id = p_viewer_id AND b.blocked_id = u.id)
                 OR (b.blocker_id = u.id AND b.blocked_id = p_viewer_id)
          )
        ORDER BY uf.created_at DESC
        LIMIT v_limit OFFSET v_offset;
    ELSIF v_kind = 'following' THEN
        RETURN QUERY
        SELECT
            TRUE,
            u.id::TEXT,
            COALESCE(NULLIF(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), ''), 'telefamuser'),
            COALESCE(NULLIF(u.username, ''), 'telefamuser'),
            COALESCE(u.avatar_media_id::TEXT, ''),
            EXISTS(SELECT 1 FROM user_follows f1 WHERE f1.follower_id = p_viewer_id AND f1.followee_id = u.id),
            EXISTS(SELECT 1 FROM user_follows f2 WHERE f2.follower_id = u.id AND f2.followee_id = p_viewer_id)
        FROM user_follows uf
        JOIN users u ON u.id = uf.followee_id
        WHERE uf.follower_id = p_target_user_id
          AND u.is_active = TRUE
          AND u.deleted_requested_at IS NULL
          AND NOT EXISTS (
              SELECT 1 FROM user_blocks b
              WHERE (b.blocker_id = p_viewer_id AND b.blocked_id = u.id)
                 OR (b.blocker_id = u.id AND b.blocked_id = p_viewer_id)
          )
        ORDER BY uf.created_at DESC
        LIMIT v_limit OFFSET v_offset;
    END IF;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Exclude soft-deleted accounts from web preview
CREATE OR REPLACE FUNCTION tf_get_web_profile_preview(
    p_username TEXT,
    p_enc_key TEXT
)
RETURNS TABLE (
    display_name TEXT,
    username TEXT,
    bio TEXT
) AS $$
DECLARE
    v_handle TEXT := LOWER(TRIM(BOTH '@' FROM TRIM(COALESCE(p_username, ''))));
BEGIN
    IF v_handle = '' THEN
        RETURN;
    END IF;
    RETURN QUERY
    SELECT
        COALESCE(NULLIF(pgp_sym_decrypt(u.display_name_encrypted, p_enc_key), ''), 'telefamuser'),
        COALESCE(NULLIF(u.username, ''), v_handle),
        CASE WHEN u.private_account OR u.privacy_view_profile <> 'anyone' THEN '' ELSE COALESCE(pgp_sym_decrypt(u.bio_encrypted, p_enc_key), '') END
    FROM users u
    WHERE u.is_active = TRUE
      AND u.deleted_requested_at IS NULL
      AND LOWER(u.username) = v_handle
    LIMIT 1;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- Permanent purge of accounts whose 30-day recovery window has expired
CREATE OR REPLACE FUNCTION tf_purge_expired_deleted_accounts()
RETURNS TABLE (purged_user_id TEXT) AS $$
BEGIN
    RETURN QUERY
    DELETE FROM users
    WHERE deleted_requested_at IS NOT NULL
      AND scheduled_purge_at IS NOT NULL
      AND scheduled_purge_at <= NOW()
    RETURNING id::TEXT;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

GRANT EXECUTE ON FUNCTION tf_is_scope_allowed(UUID, UUID, TEXT) TO telefam_app;
GRANT EXECUTE ON FUNCTION tf_purge_expired_deleted_accounts() TO telefam_app;

-- ============================================================================
-- Create Post, Rich Text Formatting, Isolated Media Processing,
-- Perceptual/Audio/Frame Fingerprinting, Adaptive Streaming & Asset Reuse
-- ============================================================================

-- Independent deduplicated audio assets (reused across multiple videos without duplication)
CREATE TABLE IF NOT EXISTS audio_assets (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    audio_sha256            TEXT NOT NULL UNIQUE,
    acoustic_fp64           TEXT NOT NULL,
    storage_filename        TEXT NOT NULL,
    mime_type               TEXT NOT NULL DEFAULT 'audio/mp4',
    codec_name              TEXT NOT NULL DEFAULT 'aac',
    sample_rate_hz          INT NOT NULL DEFAULT 44100,
    duration_ms             BIGINT NOT NULL DEFAULT 0,
    byte_size               BIGINT NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_audio_assets_fp64 ON audio_assets (acoustic_fp64);

-- Unified processed media assets registry (images, video streams, thumbnails, subtitles)
CREATE TABLE IF NOT EXISTS media_assets (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    owner_user_id           UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    media_kind              TEXT NOT NULL CHECK (media_kind IN ('image', 'video', 'audio', 'subtitle', 'thumbnail')),
    storage_filename        TEXT NOT NULL,
    mime_type               TEXT NOT NULL,
    canonical_ext           TEXT NOT NULL,
    original_sha256         TEXT NOT NULL,
    processed_sha256        TEXT NOT NULL DEFAULT '',
    width                   INT NOT NULL DEFAULT 0,
    height                  INT NOT NULL DEFAULT 0,
    duration_ms             BIGINT NOT NULL DEFAULT 0,
    byte_size               BIGINT NOT NULL DEFAULT 0,
    codec_name              TEXT NOT NULL DEFAULT '',
    bitrate_kbps            INT NOT NULL DEFAULT 0,
    audio_asset_id          UUID REFERENCES audio_assets(id) ON DELETE RESTRICT,
    reused_from_asset_id    UUID REFERENCES media_assets(id) ON DELETE SET NULL,
    metadata_json           JSONB NOT NULL DEFAULT '{}'::jsonb,
    hls_master_filename     TEXT NOT NULL DEFAULT '',
    dash_mpd_filename       TEXT NOT NULL DEFAULT '',
    processing_status       TEXT NOT NULL DEFAULT 'ready' CHECK (processing_status IN ('uploading', 'processing', 'ready', 'failed')),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_media_assets_owner ON media_assets (owner_user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_media_assets_orig_sha ON media_assets (original_sha256);
CREATE INDEX IF NOT EXISTS idx_media_assets_audio ON media_assets (audio_asset_id) WHERE audio_asset_id IS NOT NULL;

-- Multi-quality adaptive streaming & responsive variants (never upscaled past source resolution)
CREATE TABLE IF NOT EXISTS media_variants (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    asset_id                UUID NOT NULL REFERENCES media_assets(id) ON DELETE CASCADE,
    quality_label           TEXT NOT NULL CHECK (quality_label IN ('240p', '360p', '480p', '720p', '1080p', 'original', 'audio_aac', 'audio_opus')),
    storage_filename        TEXT NOT NULL,
    hls_playlist_filename   TEXT NOT NULL DEFAULT '',
    width                   INT NOT NULL DEFAULT 0,
    height                  INT NOT NULL DEFAULT 0,
    bitrate_kbps            INT NOT NULL DEFAULT 0,
    byte_size               BIGINT NOT NULL DEFAULT 0,
    verified                BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (asset_id, quality_label)
);

-- Image perceptual + cryptographic fingerprints (stores matches without rejecting reuploads)
CREATE TABLE IF NOT EXISTS image_fingerprints (
    asset_id                UUID PRIMARY KEY REFERENCES media_assets(id) ON DELETE CASCADE,
    sha256_hex              TEXT NOT NULL,
    dhash64_hex             TEXT NOT NULL,
    phash64_hex             TEXT NOT NULL,
    matched_asset_id        UUID REFERENCES media_assets(id) ON DELETE SET NULL,
    similarity_pct          INT NOT NULL DEFAULT 100 CHECK (similarity_pct BETWEEN 0 AND 100),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_image_fp_sha256 ON image_fingerprints (sha256_hex);
CREATE INDEX IF NOT EXISTS idx_image_fp_phash ON image_fingerprints (phash64_hex);
CREATE INDEX IF NOT EXISTS idx_image_fp_dhash ON image_fingerprints (dhash64_hex);

-- Video frame-level cryptographic & perceptual fingerprints (partial & re-encode searchable)
CREATE TABLE IF NOT EXISTS video_frame_fingerprints (
    id                      BIGSERIAL PRIMARY KEY,
    asset_id                UUID NOT NULL REFERENCES media_assets(id) ON DELETE CASCADE,
    frame_index             INT NOT NULL,
    timestamp_ms            BIGINT NOT NULL DEFAULT 0,
    frame_sha256            TEXT NOT NULL,
    dhash64_hex             TEXT NOT NULL,
    phash64_hex             TEXT NOT NULL,
    matched_asset_id        UUID REFERENCES media_assets(id) ON DELETE SET NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_vframe_asset ON video_frame_fingerprints (asset_id, frame_index);
CREATE INDEX IF NOT EXISTS idx_vframe_phash ON video_frame_fingerprints (phash64_hex);
CREATE INDEX IF NOT EXISTS idx_vframe_sha ON video_frame_fingerprints (frame_sha256);

-- Subtitles, Speech-to-Text Transcripts & Optional Visual Scene Descriptions (auto-reused via audio_asset_id)
CREATE TABLE IF NOT EXISTS media_transcripts (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    asset_id                UUID NOT NULL REFERENCES media_assets(id) ON DELETE CASCADE,
    audio_asset_id          UUID REFERENCES audio_assets(id) ON DELETE SET NULL,
    language_code           TEXT NOT NULL DEFAULT 'en',
    source_type             TEXT NOT NULL DEFAULT 'embedded' CHECK (source_type IN ('embedded', 'uploaded', 'stt', 'reused_audio')),
    vtt_content_encrypted   BYTEA NOT NULL,
    scene_descriptions_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (asset_id, language_code)
);

CREATE INDEX IF NOT EXISTS idx_transcripts_audio ON media_transcripts (audio_asset_id) WHERE audio_asset_id IS NOT NULL;

-- Reference tracking table preventing deletion of shared/referenced assets
CREATE TABLE IF NOT EXISTS asset_references (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    target_kind             TEXT NOT NULL CHECK (target_kind IN ('media_asset', 'audio_asset')),
    target_id               UUID NOT NULL,
    holder_kind             TEXT NOT NULL CHECK (holder_kind IN ('post', 'media_asset', 'thumbnail')),
    holder_id               UUID NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (target_kind, target_id, holder_kind, holder_id)
);

CREATE INDEX IF NOT EXISTS idx_asset_refs_lookup ON asset_references (target_kind, target_id);

CREATE OR REPLACE FUNCTION tf_guard_referenced_asset_delete()
RETURNS TRIGGER AS $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM asset_references ar
        WHERE ar.target_id = OLD.id
    ) THEN
        RAISE EXCEPTION 'cannot_delete_referenced_asset';
    END IF;
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_guard_audio_asset_delete ON audio_assets;
CREATE TRIGGER trg_guard_audio_asset_delete
    BEFORE DELETE ON audio_assets
    FOR EACH ROW EXECUTE FUNCTION tf_guard_referenced_asset_delete();

-- Posts & Post Media Attachments
CREATE TABLE IF NOT EXISTS posts (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    author_id               UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    text_encrypted          BYTEA NOT NULL DEFAULT pgp_sym_encrypt('', 'init'),
    description_encrypted   BYTEA NOT NULL DEFAULT pgp_sym_encrypt('', 'init'),
    hashtags                TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
    audience                TEXT NOT NULL DEFAULT 'public' CHECK (audience IN ('public', 'friends', 'subscribers', 'nobody')),
    font_id                 TEXT NOT NULL DEFAULT 'plus_jakarta',
    font_size_sp            INT NOT NULL DEFAULT 18 CHECK (font_size_sp BETWEEN 13 AND 34),
    text_color_hex          TEXT NOT NULL DEFAULT '#FFFFFF',
    is_bold                 BOOLEAN NOT NULL DEFAULT FALSE,
    is_italic               BOOLEAN NOT NULL DEFAULT FALSE,
    is_underline            BOOLEAN NOT NULL DEFAULT FALSE,
    background_id           TEXT NOT NULL DEFAULT 'none',
    trim_start_ms           BIGINT NOT NULL DEFAULT 0,
    trim_end_ms             BIGINT NOT NULL DEFAULT 0,
    publish_stage           TEXT NOT NULL DEFAULT 'uploading' CHECK (publish_stage IN ('uploading', 'processing', 'posted', 'failed')),
    progress_pct            INT NOT NULL DEFAULT 0 CHECK (progress_pct BETWEEN 0 AND 100),
    failure_code            TEXT NOT NULL DEFAULT '',
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_posts_author ON posts (author_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_posts_stage ON posts (publish_stage, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_posts_hashtags ON posts USING GIN (hashtags);

CREATE TABLE IF NOT EXISTS post_media (
    post_id                 UUID NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
    asset_id                UUID NOT NULL REFERENCES media_assets(id) ON DELETE CASCADE,
    thumbnail_asset_id      UUID REFERENCES media_assets(id) ON DELETE SET NULL,
    position_index          INT NOT NULL DEFAULT 0 CHECK (position_index >= 0 AND position_index < 20),
    caption_encrypted       BYTEA,
    PRIMARY KEY (post_id, position_index)
);

-- Retryable, idempotent async media processing job queue
CREATE TABLE IF NOT EXISTS media_processing_jobs (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    post_id                 UUID REFERENCES posts(id) ON DELETE CASCADE,
    asset_id                UUID NOT NULL REFERENCES media_assets(id) ON DELETE CASCADE,
    user_id                 UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    idempotency_key         TEXT NOT NULL UNIQUE,
    job_kind                TEXT NOT NULL CHECK (job_kind IN ('image', 'video', 'audio_recombine')),
    input_path              TEXT NOT NULL,
    declared_ext            TEXT NOT NULL DEFAULT 'bin',
    trim_start_ms           BIGINT NOT NULL DEFAULT 0,
    trim_end_ms             BIGINT NOT NULL DEFAULT 0,
    selected_thumb_index    INT NOT NULL DEFAULT 0,
    custom_thumb_asset_id   UUID REFERENCES media_assets(id) ON DELETE SET NULL,
    status                  TEXT NOT NULL DEFAULT 'queued' CHECK (status IN ('queued', 'processing', 'completed', 'failed')),
    attempts                INT NOT NULL DEFAULT 0,
    max_attempts            INT NOT NULL DEFAULT 4,
    last_error              TEXT NOT NULL DEFAULT '',
    locked_until            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_media_jobs_claim ON media_processing_jobs (status, locked_until, created_at);

-- Enable & Force Row-Level Security on all new Post & Media tables
ALTER TABLE audio_assets ENABLE ROW LEVEL SECURITY;
ALTER TABLE audio_assets FORCE ROW LEVEL SECURITY;
ALTER TABLE media_assets ENABLE ROW LEVEL SECURITY;
ALTER TABLE media_assets FORCE ROW LEVEL SECURITY;
ALTER TABLE media_variants ENABLE ROW LEVEL SECURITY;
ALTER TABLE media_variants FORCE ROW LEVEL SECURITY;
ALTER TABLE image_fingerprints ENABLE ROW LEVEL SECURITY;
ALTER TABLE image_fingerprints FORCE ROW LEVEL SECURITY;
ALTER TABLE video_frame_fingerprints ENABLE ROW LEVEL SECURITY;
ALTER TABLE video_frame_fingerprints FORCE ROW LEVEL SECURITY;
ALTER TABLE media_transcripts ENABLE ROW LEVEL SECURITY;
ALTER TABLE media_transcripts FORCE ROW LEVEL SECURITY;
ALTER TABLE asset_references ENABLE ROW LEVEL SECURITY;
ALTER TABLE asset_references FORCE ROW LEVEL SECURITY;
ALTER TABLE posts ENABLE ROW LEVEL SECURITY;
ALTER TABLE posts FORCE ROW LEVEL SECURITY;
ALTER TABLE post_media ENABLE ROW LEVEL SECURITY;
ALTER TABLE post_media FORCE ROW LEVEL SECURITY;
ALTER TABLE media_processing_jobs ENABLE ROW LEVEL SECURITY;
ALTER TABLE media_processing_jobs FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS audio_assets_policy ON audio_assets;
CREATE POLICY audio_assets_policy ON audio_assets
    USING (current_setting('app.current_role', true) IN ('system_auth', 'member', 'moderator', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('system_auth', 'admin'));

DROP POLICY IF EXISTS media_assets_policy ON media_assets;
CREATE POLICY media_assets_policy ON media_assets
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'moderator', 'admin')
        OR owner_user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
        OR (
            processing_status = 'ready'
            AND NOT EXISTS (
                SELECT 1 FROM user_blocks b
                WHERE (b.blocker_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID AND b.blocked_id = media_assets.owner_user_id)
                   OR (b.blocker_id = media_assets.owner_user_id AND b.blocked_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID)
            )
        )
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR owner_user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

DROP POLICY IF EXISTS media_variants_policy ON media_variants;
CREATE POLICY media_variants_policy ON media_variants
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'member', 'moderator', 'admin')
    )
    WITH CHECK (current_setting('app.current_role', true) IN ('system_auth', 'admin'));

DROP POLICY IF EXISTS image_fingerprints_policy ON image_fingerprints;
CREATE POLICY image_fingerprints_policy ON image_fingerprints
    USING (current_setting('app.current_role', true) IN ('system_auth', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('system_auth', 'admin'));

DROP POLICY IF EXISTS video_frame_fingerprints_policy ON video_frame_fingerprints;
CREATE POLICY video_frame_fingerprints_policy ON video_frame_fingerprints
    USING (current_setting('app.current_role', true) IN ('system_auth', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('system_auth', 'admin'));

DROP POLICY IF EXISTS media_transcripts_policy ON media_transcripts;
CREATE POLICY media_transcripts_policy ON media_transcripts
    USING (current_setting('app.current_role', true) IN ('system_auth', 'member', 'moderator', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('system_auth', 'admin'));

DROP POLICY IF EXISTS asset_references_policy ON asset_references;
CREATE POLICY asset_references_policy ON asset_references
    USING (current_setting('app.current_role', true) IN ('system_auth', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('system_auth', 'admin'));

DROP POLICY IF EXISTS posts_isolation_policy ON posts;
CREATE POLICY posts_isolation_policy ON posts
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'moderator', 'admin')
        OR author_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
        OR (
            publish_stage = 'posted'
            AND NOT EXISTS (
                SELECT 1 FROM user_blocks b
                WHERE (b.blocker_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID AND b.blocked_id = posts.author_id)
                   OR (b.blocker_id = posts.author_id AND b.blocked_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID)
            )
            AND (
                audience = 'public'
                OR (audience = 'friends' AND tf_is_scope_allowed(NULLIF(current_setting('app.current_user_id', true), '')::UUID, posts.author_id, 'friends'))
                OR (audience = 'subscribers' AND EXISTS(SELECT 1 FROM user_follows f WHERE f.follower_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID AND f.followee_id = posts.author_id))
            )
        )
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR author_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

DROP POLICY IF EXISTS post_media_policy ON post_media;
CREATE POLICY post_media_policy ON post_media
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'moderator', 'admin')
        OR EXISTS (SELECT 1 FROM posts p WHERE p.id = post_media.post_id)
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR EXISTS (
            SELECT 1 FROM posts p
            WHERE p.id = post_media.post_id
              AND p.author_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
        )
    );

DROP POLICY IF EXISTS media_jobs_policy ON media_processing_jobs;
CREATE POLICY media_jobs_policy ON media_processing_jobs
    USING (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    )
    WITH CHECK (
        current_setting('app.current_role', true) IN ('system_auth', 'admin')
        OR user_id = NULLIF(current_setting('app.current_user_id', true), '')::UUID
    );

GRANT SELECT, INSERT, UPDATE, DELETE ON audio_assets TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON media_assets TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON media_variants TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON image_fingerprints TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON video_frame_fingerprints TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON media_transcripts TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON asset_references TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON posts TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON post_media TO telefam_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON media_processing_jobs TO telefam_app;
GRANT USAGE, SELECT ON SEQUENCE video_frame_fingerprints_id_seq TO telefam_app;


