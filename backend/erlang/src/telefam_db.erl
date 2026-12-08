-module(telefam_db).

-export([
    consume_otp_rate_limit/3,
    create_otp_challenge/4,
    verify_otp_challenge/3,
    upsert_user_by_phone/3,
    upsert_user_by_provider/5,
    create_device_bound_session/4,
    validate_device_bound_session/2,
    rotate_refresh_session/2,
    get_user_profile/2,
    update_user_profile/3,
    link_verified_phone/4,
    save_user_media/4,
    delete_cover_media/3,
    get_media_file_for_read/3,
    revoke_session_by_access_token/2,
    list_community_members/7,
    toggle_follow_with_risk/6,
    get_public_profile/3,
    list_profile_connections/6,
    set_user_nickname/4,
    set_user_block/4,
    list_blocked_users/2,
    submit_user_report/5,
    update_privacy_settings/5,
    update_all_settings/3,
    export_user_data/2,
    get_auth_method_and_phone/2,
    verify_account_ownership_for_delete/4,
    schedule_account_deletion/3,
    purge_expired_accounts/0,
    create_support_ticket/6,
    list_support_tickets/2,
    get_web_profile_preview/1,
    log_audit/7,
    register_uploaded_media_asset/5,
    create_post/4,
    get_post_status/3,
    claim_next_media_job/0,
    mark_media_job_retry/3,
    complete_media_job_image/3,
    complete_media_job_video/3,
    get_media_asset_for_recombine/3,
    save_recombined_video/4,
    get_asset_subtitles/3,
    search_fingerprints/4
]).

with_rls_tx(Role, UserId, DeviceHex, Fun) ->
    Result = poolboy:transaction(telefam_db_pool, fun(Worker) ->
        gen_server:call(Worker, {with_transaction, fun(Conn) ->
            {ok, _, _} = db_equery(Conn, "SELECT set_config('app.current_role', $1, true)", [Role]),
            case UserId of
                undefined -> ok;
                Uid -> {ok, _, _} = db_equery(Conn, "SELECT set_config('app.current_user_id', $1, true)", [Uid])
            end,
            case DeviceHex of
                undefined -> ok;
                DHex -> {ok, _, _} = db_equery(Conn, "SELECT set_config('app.current_device_hash', $1, true)", [DHex])
            end,
            Fun(Conn)
        end}, 8000)
    end),
    case Result of
        {rollback, _SafeToDiscard} -> {error, database_transaction_failed};
        Other -> Other
    end.

%% epgsql 4.7.1 includes the command count for SELECT and RETURNING results.
%% Keep the established internal shape used by telefam_db's query matches.
db_equery(Conn, Sql, Params) ->
    case epgsql:equery(Conn, Sql, Params) of
        {ok, _Count, Columns, Rows} -> {ok, Columns, Rows};
        Result -> Result
    end.

generate_random_username() ->
    <<N:64/unsigned-integer>> = crypto:strong_rand_bytes(8),
    Num = 10000000 + (N rem 90000000),
    list_to_binary(io_lib:format("tele~B", [Num])).

derive_default_name(EmailPlain, NamePlain) ->
    CleanRaw = string:trim(NamePlain),
    case CleanRaw of
        <<>> ->
            case binary:split(EmailPlain, <<"@">>) of
                [Prefix, _] when byte_size(Prefix) > 0 ->
                    binary:part(Prefix, 0, min(byte_size(Prefix), 30));
                _ ->
                    <<"telefamuser">>
            end;
        _ ->
            binary:part(CleanRaw, 0, min(byte_size(CleanRaw), 40))
    end.

consume_otp_rate_limit(DeviceHashHex, IpHmacHex, PhoneHmacHex) ->
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        DevKey = <<"d:", DeviceHashHex/binary>>,
        IpKey = <<"i:", IpHmacHex/binary>>,
        PhKey = <<"p:", PhoneHmacHex/binary>>,
        {ok, _, [{Allowed, Hourly, Retry}]} = db_equery(
            Conn,
            "SELECT allowed, in_hourly_cooldown, retry_after_seconds FROM tf_consume_otp_rate_limit($1, $2, $3)",
            [DevKey, IpKey, PhKey]
        ),
        {Allowed, Hourly, Retry}
    end).

create_otp_challenge(PhoneHmac, DeviceHash, IpHmac, OtpHash) ->
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        {ok, _} = db_equery(
            Conn,
            "UPDATE otp_challenges SET used_at = NOW() WHERE phone_hmac = $1 AND device_id_hash = $2 AND used_at IS NULL",
            [PhoneHmac, DeviceHash]
        ),
        {ok, 1} = db_equery(
            Conn,
            "INSERT INTO otp_challenges (phone_hmac, device_id_hash, ip_hmac, otp_hash, expires_at) "
            "VALUES ($1, $2, $3, $4, NOW() + INTERVAL '5 minutes')",
            [PhoneHmac, DeviceHash, IpHmac, OtpHash]
        ),
        ok
    end).

verify_otp_challenge(PhoneHmac, DeviceHash, SubmittedOtpHash) ->
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "SELECT id, otp_hash, attempts, max_attempts FROM otp_challenges "
            "WHERE phone_hmac = $1 AND device_id_hash = $2 AND used_at IS NULL AND expires_at > NOW() "
            "ORDER BY created_at DESC LIMIT 1 FOR UPDATE",
            [PhoneHmac, DeviceHash]
        ) of
            {ok, _, [{ChallengeId, StoredHash, Attempts, MaxAttempts}]} ->
                case Attempts >= MaxAttempts of
                    true ->
                        {error, max_attempts_exceeded};
                    false ->
                        case telefam_crypto:constant_time_equals(StoredHash, SubmittedOtpHash) of
                            true ->
                                {ok, 1} = db_equery(
                                    Conn,
                                    "UPDATE otp_challenges SET used_at = NOW() WHERE id = $1",
                                    [ChallengeId]
                                ),
                                ok;
                            false ->
                                {ok, 1} = db_equery(
                                    Conn,
                                    "UPDATE otp_challenges SET attempts = attempts + 1 WHERE id = $1",
                                    [ChallengeId]
                                ),
                                {error, invalid_otp}
                        end
                end;
            {ok, _, []} ->
                {error, otp_expired_or_missing}
        end
    end).

upsert_user_by_phone(PhoneHmac, PhonePlain, Platform) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        upsert_phone_with_unique_username(Conn, PhoneHmac, PhonePlain, EncKey, Platform, 5)
    end).

upsert_phone_with_unique_username(_Conn, _PhoneHmac, _PhonePlain, _EncKey, _Platform, 0) ->
    erlang:error(username_generation_exhausted);
upsert_phone_with_unique_username(Conn, PhoneHmac, PhonePlain, EncKey, Platform, Retries) ->
    WasDeleted = case db_equery(Conn, "SELECT deleted_requested_at IS NOT NULL FROM users WHERE phone_hmac = $1", [PhoneHmac]) of
        {ok, _, [{true}]} -> true;
        _ -> false
    end,
    Handle = generate_random_username(),
    case db_equery(
        Conn,
        "INSERT INTO users (phone_hmac, phone_encrypted, phone_verified, display_name_encrypted, username, auth_method) "
        "VALUES ($1, pgp_sym_encrypt($2, $3), TRUE, pgp_sym_encrypt('telefamuser', $3), $4, 'phone') "
        "ON CONFLICT (phone_hmac) DO UPDATE SET "
        "phone_verified = TRUE, is_active = TRUE, deleted_requested_at = NULL, "
        "scheduled_purge_at = NULL, deletion_reason_encrypted = NULL, updated_at = NOW() "
        "RETURNING id::text, role",
        [PhoneHmac, PhonePlain, EncKey, Handle]
    ) of
        {ok, _, [{UserId, Role}]} ->
            Pepper = telefam_crypto:pepper(),
            maybe_upsert_phone_prefix_signal(Conn, UserId, PhonePlain, Pepper),
            {UserId, Role, Platform, WasDeleted};
        {error, {error, error, <<"23505">>, _, _, _}} ->
            upsert_phone_with_unique_username(Conn, PhoneHmac, PhonePlain, EncKey, Platform, Retries - 1)
    end.

upsert_user_by_provider(Provider, SubHmac, EmailHmac, EmailPlain, NamePlain) ->
    EncKey = telefam_crypto:encryption_key(),
    DefaultName = derive_default_name(EmailPlain, NamePlain),
    {SubCol, MethodBin} = case Provider of
        google -> {"google_sub_hmac", <<"google">>};
        apple -> {"apple_sub_hmac", <<"apple">>}
    end,
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        upsert_provider_with_unique_username(Conn, SubCol, MethodBin, SubHmac, EmailHmac, EmailPlain, DefaultName, EncKey, 5)
    end).

upsert_provider_with_unique_username(_Conn, _SubCol, _MethodBin, _SubHmac, _EmailHmac, _EmailPlain, _DefaultName, _EncKey, 0) ->
    erlang:error(username_generation_exhausted);
upsert_provider_with_unique_username(Conn, SubCol, MethodBin, SubHmac, EmailHmac, EmailPlain, DefaultName, EncKey, Retries) ->
    WasDeleted = case db_equery(
        Conn,
        lists:flatten(io_lib:format("SELECT deleted_requested_at IS NOT NULL FROM users WHERE ~s = $1", [SubCol])),
        [SubHmac]
    ) of
        {ok, _, [{true}]} -> true;
        _ -> false
    end,
    Handle = generate_random_username(),
    Sql = lists:flatten(io_lib:format(
        "INSERT INTO users (~s, email_hmac, email_encrypted, display_name_encrypted, username, auth_method) "
        "VALUES ($1, $2, pgp_sym_encrypt($3, $4), pgp_sym_encrypt($5, $4), $6, $7) "
        "ON CONFLICT (~s) DO UPDATE SET "
        "email_hmac = EXCLUDED.email_hmac, "
        "email_encrypted = EXCLUDED.email_encrypted, "
        "is_active = TRUE, deleted_requested_at = NULL, scheduled_purge_at = NULL, deletion_reason_encrypted = NULL, "
        "updated_at = NOW() "
        "RETURNING id::text, role",
        [SubCol, SubCol]
    )),
    case db_equery(Conn, Sql, [SubHmac, EmailHmac, EmailPlain, EncKey, DefaultName, Handle, MethodBin]) of
        {ok, _, [{UserId, Role}]} ->
            Pepper = telefam_crypto:pepper(),
            maybe_upsert_email_domain_signal(Conn, UserId, EmailPlain, Pepper),
            {UserId, Role, WasDeleted};
        {error, {error, error, <<"23505">>, _, _, _}} ->
            upsert_provider_with_unique_username(Conn, SubCol, MethodBin, SubHmac, EmailHmac, EmailPlain, DefaultName, EncKey, Retries - 1)
    end.

create_device_bound_session(UserId, Role, DeviceHash, Platform) ->
    AccessToken = telefam_crypto:generate_token(),
    RefreshToken = telefam_crypto:generate_token(),
    AccessHash = telefam_crypto:sha256_bin(AccessToken),
    RefreshHash = telefam_crypto:sha256_bin(RefreshToken),
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        {ok, _} = db_equery(
            Conn,
            "INSERT INTO user_devices (user_id, stable_device_id_hash, platform) "
            "VALUES ($1::uuid, $2, $3) "
            "ON CONFLICT (user_id, stable_device_id_hash) DO UPDATE SET "
            "last_seen_at = NOW(), platform = EXCLUDED.platform, revoked_at = NULL",
            [UserId, DeviceHash, Platform]
        ),
        {ok, _} = db_equery(
            Conn,
            "UPDATE user_sessions SET revoked_at = NOW(), revocation_reason = 'superseded' "
            "WHERE user_id = $1::uuid AND device_id_hash = $2 AND revoked_at IS NULL",
            [UserId, DeviceHash]
        ),
        {ok, 1} = db_equery(
            Conn,
            "INSERT INTO user_sessions (user_id, device_id_hash, access_token_hash, refresh_token_hash, role, expires_at, refresh_expires_at) "
            "VALUES ($1::uuid, $2, $3, $4, $5, NOW() + INTERVAL '15 minutes', NOW() + INTERVAL '30 days')",
            [UserId, DeviceHash, AccessHash, RefreshHash, Role]
        ),
        upsert_contact_signal_in_conn(Conn, UserId, <<"shared_device_peer">>, DeviceHash, 30),
        {ok, AccessToken, RefreshToken, 900}
    end).

validate_device_bound_session(AccessToken, DeviceHash) ->
    AccessHash = telefam_crypto:sha256_bin(AccessToken),
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "SELECT s.id::text, s.user_id::text, s.device_id_hash, s.role, s.revoked_at, s.expires_at > NOW(), "
            "(u.is_active AND u.deleted_requested_at IS NULL) "
            "FROM user_sessions s JOIN users u ON u.id = s.user_id "
            "WHERE s.access_token_hash = $1",
            [AccessHash]
        ) of
            {ok, _, [{SessionId, UserId, StoredDevHash, Role, RevokedAt, NotExpired, IsActive}]} ->
                case {RevokedAt, NotExpired, IsActive, telefam_crypto:constant_time_equals(StoredDevHash, DeviceHash)} of
                    {null, true, true, true} ->
                        {ok, #{session_id => SessionId, user_id => UserId, role => Role}};
                    {_, _, _, false} ->
                        db_equery(Conn, "UPDATE user_sessions SET revoked_at = NOW(), revocation_reason = 'device_mismatch' WHERE id = $1::uuid", [SessionId]),
                        {error, device_mismatch};
                    _ ->
                        {error, session_invalid}
                end;
            {ok, _, []} ->
                {error, session_not_found}
        end
    end).

rotate_refresh_session(RefreshToken, DeviceHash) ->
    RefreshHash = telefam_crypto:sha256_bin(RefreshToken),
    NewAccess = telefam_crypto:generate_token(),
    NewRefresh = telefam_crypto:generate_token(),
    NewAccessHash = telefam_crypto:sha256_bin(NewAccess),
    NewRefreshHash = telefam_crypto:sha256_bin(NewRefresh),
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "SELECT s.id::text, s.user_id::text, s.device_id_hash, s.token_family_id::text, s.role, "
            "s.revoked_at, s.refresh_expires_at > NOW(), (u.is_active AND u.deleted_requested_at IS NULL) "
            "FROM user_sessions s JOIN users u ON u.id = s.user_id "
            "WHERE s.refresh_token_hash = $1 FOR UPDATE OF s",
            [RefreshHash]
        ) of
            {ok, _, [{SessionId, UserId, StoredDevHash, FamilyId, Role, RevokedAt, NotExpired, UserActive}]} ->
                case {RevokedAt, NotExpired, UserActive, telefam_crypto:constant_time_equals(StoredDevHash, DeviceHash)} of
                    {null, true, true, true} ->
                        {ok, 1} = db_equery(
                            Conn,
                            "UPDATE user_sessions SET revoked_at = NOW(), revocation_reason = 'rotated' WHERE id = $1::uuid",
                            [SessionId]
                        ),
                        {ok, 1} = db_equery(
                            Conn,
                            "INSERT INTO user_sessions (user_id, device_id_hash, token_family_id, access_token_hash, refresh_token_hash, role, expires_at, refresh_expires_at) "
                            "VALUES ($1::uuid, $2, $3::uuid, $4, $5, $6, NOW() + INTERVAL '15 minutes', NOW() + INTERVAL '30 days')",
                            [UserId, DeviceHash, FamilyId, NewAccessHash, NewRefreshHash, Role]
                        ),
                        {ok, NewAccess, NewRefresh, 900, UserId, Role};
                    _ ->
                        db_equery(
                            Conn,
                            "UPDATE user_sessions SET revoked_at = NOW(), revocation_reason = 'reuse_detected' WHERE token_family_id = $1::uuid AND revoked_at IS NULL",
                            [FamilyId]
                        ),
                        {error, token_reuse_revoked}
                end;
            {ok, _, []} ->
                {error, invalid_refresh_token}
        end
    end).

get_user_profile(UserId, Role) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        read_profile_in_conn(Conn, UserId, EncKey)
    end).

read_profile_in_conn(Conn, UserId, EncKey) ->
    case db_equery(
        Conn,
        "SELECT id::text, role, auth_method, "
        "COALESCE(pgp_sym_decrypt(phone_encrypted, $2), ''), "
        "phone_verified, "
        "COALESCE(pgp_sym_decrypt(email_encrypted, $2), ''), "
        "COALESCE(pgp_sym_decrypt(display_name_encrypted, $2), 'telefamuser'), "
        "COALESCE(username, ''), "
        "COALESCE(pgp_sym_decrypt(bio_encrypted, $2), ''), "
        "COALESCE(country_iso, ''), "
        "COALESCE(gender, 'prefer_not_to_say'), "
        "COALESCE(pgp_sym_decrypt(dob_encrypted, $2), ''), "
        "COALESCE(avatar_media_id::text, ''), "
        "followers_count, following_count, subscribers_count, "
        "privacy_show_followers, privacy_show_following, privacy_show_subscribers, "
        "private_account, privacy_view_profile, privacy_message_request, privacy_copy_messages, "
        "privacy_download_media, privacy_forward_messages, privacy_screenshot_chats, "
        "privacy_followers_scope, privacy_following_scope, privacy_subscribers_scope, "
        "privacy_online_indicator, privacy_typing_indicator, privacy_last_seen, "
        "privacy_read_receipts, privacy_delivery_status, "
        "notif_push, notif_email, notif_sms, "
        "pref_suggested_content, pref_language, pref_video_quality "
        "FROM users WHERE id = $1::uuid AND is_active = TRUE AND deleted_requested_at IS NULL",
        [UserId, EncKey]
    ) of
        {ok, _, [{Uid, UserRole, AuthMethod, Phone, PhoneVerified, Email, DisplayName, Username, Bio, CountryIso, Gender, Dob, AvatarId,
                  Followers, Following, Subscribers, ShowFollowers, ShowFollowing, ShowSubscribers,
                  PrivAcct, PrivView, PrivMsgReq, PrivCopyMsg, PrivDlMedia, PrivFwdMsg, PrivShot,
                  PrivFolScope, PrivFingScope, PrivSubsScope, PrivOnline, PrivTyping, PrivLastSeen,
                  PrivReadRec, PrivDeliv, NotifPush, NotifEmail, NotifSms,
                  PrefSuggested, PrefLang, PrefVideoQ}]} ->
            {ok, _, CoverRows} = db_equery(
                Conn,
                "SELECT id::text, fingerprint_sha256 FROM user_media "
                "WHERE user_id = $1::uuid AND media_kind = 'cover' "
                "ORDER BY sort_order ASC, created_at ASC LIMIT 5",
                [UserId]
            ),
            Covers = [#{
                id => list_to_binary(Cid),
                url => <<"/api/v1/media/", (list_to_binary(Cid))/binary>>,
                fingerprint_sha256 => Fp
            } || {Cid, Fp} <- CoverRows],
            AvatarUrl = case AvatarId of
                <<>> -> <<>>;
                "" -> <<>>;
                Aid -> <<"/api/v1/media/", (list_to_binary(Aid))/binary>>
            end,
            {ok, #{
                user_id => list_to_binary(Uid),
                role => UserRole,
                auth_method => AuthMethod,
                phone => Phone,
                phone_verified => PhoneVerified,
                email => Email,
                display_name => DisplayName,
                username => Username,
                bio => Bio,
                country_iso => CountryIso,
                gender => Gender,
                date_of_birth => Dob,
                avatar_url => AvatarUrl,
                cover_images => Covers,
                followers_count => Followers,
                following_count => Following,
                subscribers_count => Subscribers,
                privacy_show_followers => ShowFollowers,
                privacy_show_following => ShowFollowing,
                privacy_show_subscribers => ShowSubscribers,
                private_account => PrivAcct,
                privacy_view_profile => PrivView,
                privacy_message_request => PrivMsgReq,
                privacy_copy_messages => PrivCopyMsg,
                privacy_download_media => PrivDlMedia,
                privacy_forward_messages => PrivFwdMsg,
                privacy_screenshot_chats => PrivShot,
                privacy_followers_scope => PrivFolScope,
                privacy_following_scope => PrivFingScope,
                privacy_subscribers_scope => PrivSubsScope,
                privacy_online_indicator => PrivOnline,
                privacy_typing_indicator => PrivTyping,
                privacy_last_seen => PrivLastSeen,
                privacy_read_receipts => PrivReadRec,
                privacy_delivery_status => PrivDeliv,
                notif_push => NotifPush,
                notif_email => NotifEmail,
                notif_sms => NotifSms,
                pref_suggested_content => PrefSuggested,
                pref_language => PrefLang,
                pref_video_quality => PrefVideoQ
            }};
        _ ->
            {error, not_found}
    end.

update_user_profile(UserId, Role, #{
    display_name := DisplayName,
    username := Username,
    country_iso := CountryIso,
    gender := Gender,
    date_of_birth := Dob,
    bio := Bio
}) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "UPDATE users SET "
            "display_name_encrypted = pgp_sym_encrypt($2, $8), "
            "username = $3, "
            "country_iso = $4, "
            "gender = $5, "
            "dob_encrypted = pgp_sym_encrypt($6, $8), "
            "bio_encrypted = pgp_sym_encrypt($7, $8), "
            "updated_at = NOW() "
            "WHERE id = $1::uuid AND is_active = TRUE",
            [UserId, DisplayName, Username, CountryIso, Gender, Dob, Bio, EncKey]
        ) of
            {ok, 1} ->
                Pepper = telefam_crypto:pepper(),
                maybe_upsert_country_signal(Conn, UserId, CountryIso, Pepper),
                read_profile_in_conn(Conn, UserId, EncKey);
            {error, {error, error, <<"23505">>, _, _, _}} ->
                {error, username_taken};
            {error, _} ->
                {error, update_failed}
        end
    end).

link_verified_phone(UserId, Role, PhoneHmac, PhonePlain) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "UPDATE users SET phone_hmac = $2, phone_encrypted = pgp_sym_encrypt($3, $4), "
            "phone_verified = TRUE, updated_at = NOW() "
            "WHERE id = $1::uuid AND is_active = TRUE",
            [UserId, PhoneHmac, PhonePlain, EncKey]
        ) of
            {ok, 1} ->
                Pepper = telefam_crypto:pepper(),
                maybe_upsert_phone_prefix_signal(Conn, UserId, PhonePlain, Pepper),
                read_profile_in_conn(Conn, UserId, EncKey);
            {error, {error, error, <<"23505">>, _, _, _}} -> {error, phone_already_in_use};
            {error, _} -> {error, update_failed}
        end
    end).

save_user_media(UserId, Role, Kind, #{
    storage_filename := Filename,
    mime_type := Mime,
    byte_size := ByteSize,
    width := Width,
    height := Height,
    fingerprint_sha256 := Fingerprint
}) ->
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        OldFiles = case Kind of
            <<"avatar">> ->
                {ok, _, OldRows} = db_equery(
                    Conn,
                    "DELETE FROM user_media WHERE user_id = $1::uuid AND media_kind = 'avatar' RETURNING storage_filename",
                    [UserId]
                ),
                [F || {F} <- OldRows];
            <<"cover">> ->
                {ok, _, [{Count}]} = db_equery(
                    Conn,
                    "SELECT COUNT(*) FROM user_media WHERE user_id = $1::uuid AND media_kind = 'cover'",
                    [UserId]
                ),
                case Count >= 5 of
                    true -> throw({abort_tx, cover_limit_reached});
                    false -> []
                end
        end,
        {ok, _, [{NewId}]} = db_equery(
            Conn,
            "INSERT INTO user_media (user_id, media_kind, storage_filename, mime_type, byte_size, width, height, fingerprint_sha256) "
            "VALUES ($1::uuid, $2, $3, $4, $5, $6, $7, $8) RETURNING id::text",
            [UserId, Kind, Filename, Mime, ByteSize, Width, Height, Fingerprint]
        ),
        case Kind of
            <<"avatar">> ->
                {ok, 1} = db_equery(
                    Conn,
                    "UPDATE users SET avatar_media_id = $2::uuid, updated_at = NOW() WHERE id = $1::uuid",
                    [UserId, NewId]
                );
            _ -> ok
        end,
        {ok, list_to_binary(NewId), OldFiles}
    end).

delete_cover_media(UserId, Role, MediaId) ->
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "DELETE FROM user_media WHERE id = $1::uuid AND user_id = $2::uuid AND media_kind = 'cover' "
            "RETURNING storage_filename",
            [MediaId, UserId]
        ) of
            {ok, _, [{Filename}]} -> {ok, Filename};
            {ok, _, []} -> {error, not_found}
        end
    end).

get_media_file_for_read(UserId, Role, MediaId) ->
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "SELECT storage_filename, mime_type FROM user_media WHERE id = $1::uuid",
            [MediaId]
        ) of
            {ok, _, [{Filename, Mime}]} -> {ok, Filename, Mime};
            {ok, _, []} -> {error, not_found}
        end
    end).

revoke_session_by_access_token(AccessToken, DeviceHash) ->
    AccessHash = telefam_crypto:sha256_bin(AccessToken),
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        {ok, _} = db_equery(
            Conn,
            "UPDATE user_sessions SET revoked_at = NOW(), revocation_reason = 'logout' "
            "WHERE access_token_hash = $1 AND device_id_hash = $2 AND revoked_at IS NULL",
            [AccessHash, DeviceHash]
        ),
        ok
    end).

list_community_members(UserId, Role, Tab, Query, Sort, Limit, Offset) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        {ok, _, Rows} = db_equery(
            Conn,
            "SELECT user_id, display_name, username, avatar_media_id, i_follow, follows_me, suggestion_score "
            "FROM tf_list_community_members($1::uuid, $2, $3, $4, $5, $6, $7)",
            [UserId, Tab, Query, Sort, EncKey, Limit, Offset]
        ),
        Members = [begin
            UidBin = to_bin(MemberId),
            AvatarBin = to_bin(AvatarMediaId),
            AvatarUrl = case AvatarBin of
                <<>> -> <<>>;
                Aid -> <<"/api/v1/media/", Aid/binary>>
            end,
            RelState = case {IFollow, FollowsMe} of
                {true, true} -> <<"friends">>;
                {true, false} -> <<"following">>;
                {false, true} -> <<"follow_back">>;
                {false, false} -> <<"none">>
            end,
            #{
                user_id => UidBin,
                display_name => to_bin(DisplayName),
                username => to_bin(Username),
                avatar_url => AvatarUrl,
                i_follow => IFollow,
                follows_me => FollowsMe,
                relationship_state => RelState,
                suggested => (SuggestionScore >= 20)
            }
        end || {MemberId, DisplayName, Username, AvatarMediaId, IFollow, FollowsMe, SuggestionScore} <- Rows],
        {ok, Members}
    end).

toggle_follow_with_risk(UserId, Role, TargetUserId, Action, DeviceHash, IpHmac) ->
    SelfUid = to_bin(UserId),
    TargetBin = to_bin(TargetUserId),
    case string:lowercase(SelfUid) =:= string:lowercase(TargetBin) of
        true ->
            {error, cannot_follow_self};
        false ->
            with_rls_tx(Role, SelfUid, undefined, fun(Conn) ->
                {ok, _, [{IsBlocked}]} = db_equery(
                    Conn,
                    "SELECT EXISTS(SELECT 1 FROM user_blocks "
                    "WHERE (blocker_id = $1::uuid AND blocked_id = $2::uuid) "
                    "OR (blocker_id = $2::uuid AND blocked_id = $1::uuid))",
                    [SelfUid, TargetBin]
                ),
                case IsBlocked of
                    true ->
                        {error, target_not_found};
                    false ->
                        {ok, _, [{Allowed, RiskScore, RetryAfter, _Reason}]} = db_equery(
                            Conn,
                            "SELECT allowed, risk_score, retry_after_seconds, reason "
                            "FROM tf_evaluate_follow_action_risk($1::uuid, $2::uuid, $3, $4)",
                            [SelfUid, TargetBin, DeviceHash, IpHmac]
                        ),
                        case Allowed of
                            false ->
                                {error, {risk_blocked, RiskScore, RetryAfter}};
                            true ->
                                MutateRes = case Action of
                                    <<"follow">> ->
                                        db_equery(
                                            Conn,
                                            "INSERT INTO user_follows (follower_id, followee_id) VALUES ($1::uuid, $2::uuid) "
                                            "ON CONFLICT (follower_id, followee_id) DO NOTHING",
                                            [SelfUid, TargetBin]
                                        );
                                    <<"unfollow">> ->
                                        db_equery(
                                            Conn,
                                            "DELETE FROM user_follows WHERE follower_id = $1::uuid AND followee_id = $2::uuid",
                                            [SelfUid, TargetBin]
                                        )
                                end,
                                case MutateRes of
                                    {ok, _} ->
                                        read_follow_result(Conn, SelfUid, TargetBin, Action, RiskScore);
                                    {ok, _, _} ->
                                        read_follow_result(Conn, SelfUid, TargetBin, Action, RiskScore);
                                    {error, {error, error, <<"23503">>, _, _, _}} ->
                                        {error, target_not_found};
                                    {error, _} ->
                                        {error, follow_failed}
                                end
                        end
                end
            end)
    end.

read_follow_result(Conn, SelfUid, TargetBin, Action, RiskScore) ->
    IFollow = (Action =:= <<"follow">>),
    {ok, _, [{FollowsMe}]} = db_equery(
        Conn,
        "SELECT EXISTS(SELECT 1 FROM user_follows WHERE follower_id = $2::uuid AND followee_id = $1::uuid)",
        [SelfUid, TargetBin]
    ),
    {ok, _, [{OwnerFollowingCount}]} = db_equery(
        Conn,
        "SELECT following_count FROM users WHERE id = $1::uuid",
        [SelfUid]
    ),
    RelState = case {IFollow, FollowsMe} of
        {true, true} -> <<"friends">>;
        {true, false} -> <<"following">>;
        {false, true} -> <<"follow_back">>;
        {false, false} -> <<"none">>
    end,
    {ok, #{
        target_user_id => TargetBin,
        i_follow => IFollow,
        follows_me => FollowsMe,
        relationship_state => RelState,
        owner_following_count => OwnerFollowingCount,
        risk_score => RiskScore
    }}.

maybe_upsert_phone_prefix_signal(Conn, UserId, PhonePlain, Pepper) when is_binary(PhonePlain), byte_size(PhonePlain) >= 7 ->
    Prefix = binary:part(PhonePlain, 0, min(byte_size(PhonePlain), 7)),
    SignalHmac = telefam_crypto:hmac_sha256_bin(Pepper, <<"prefix:", Prefix/binary>>),
    upsert_contact_signal_in_conn(Conn, UserId, <<"phone_prefix">>, SignalHmac, 25);
maybe_upsert_phone_prefix_signal(_, _, _, _) ->
    ok.

maybe_upsert_email_domain_signal(Conn, UserId, EmailPlain, Pepper) when is_binary(EmailPlain) ->
    case binary:split(string:lowercase(string:trim(EmailPlain)), <<"@">>) of
        [_Local, Domain] when byte_size(Domain) >= 4 ->
            PublicDomains = [
                <<"gmail.com">>, <<"googlemail.com">>, <<"yahoo.com">>,
                <<"outlook.com">>, <<"hotmail.com">>, <<"live.com">>,
                <<"icloud.com">>, <<"me.com">>, <<"proton.me">>, <<"protonmail.com">>
            ],
            case lists:member(Domain, PublicDomains) of
                true -> ok;
                false ->
                    SignalHmac = telefam_crypto:hmac_sha256_bin(Pepper, <<"domain:", Domain/binary>>),
                    upsert_contact_signal_in_conn(Conn, UserId, <<"email_domain">>, SignalHmac, 20)
            end;
        _ ->
            ok
    end;
maybe_upsert_email_domain_signal(_, _, _, _) ->
    ok.

maybe_upsert_country_signal(Conn, UserId, CountryIso, Pepper) when is_binary(CountryIso), byte_size(CountryIso) =:= 2 ->
    SignalHmac = telefam_crypto:hmac_sha256_bin(Pepper, <<"country:", CountryIso/binary>>),
    upsert_contact_signal_in_conn(Conn, UserId, <<"country_cluster">>, SignalHmac, 12);
maybe_upsert_country_signal(_, _, _, _) ->
    ok.

upsert_contact_signal_in_conn(Conn, UserId, SignalType, SignalHmac, Weight) ->
    _ = db_equery(
        Conn,
        "INSERT INTO user_contact_signals (user_id, signal_type, signal_hmac, weight) "
        "VALUES ($1::uuid, $2, $3, $4) "
        "ON CONFLICT (user_id, signal_type, signal_hmac) DO UPDATE SET weight = GREATEST(user_contact_signals.weight, EXCLUDED.weight)",
        [to_bin(UserId), SignalType, SignalHmac, Weight]
    ),
    ok.

to_bin(B) when is_binary(B) -> B;
to_bin(L) when is_list(L) -> list_to_binary(L);
to_bin(_) -> <<>>.

get_public_profile(UserId, Role, TargetLookup) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "SELECT user_id, display_name, username, custom_nickname, bio, country_iso, avatar_media_id, "
            "followers_count, following_count, subscribers_count, "
            "privacy_show_followers, privacy_show_following, privacy_show_subscribers, "
            "i_follow, follows_me, is_self "
            "FROM tf_get_public_profile($1::uuid, $2, $3)",
            [UserId, TargetLookup, EncKey]
        ) of
            {ok, _, [{TargetUid, DisplayName, Username, CustomNickname, Bio, CountryIso, AvatarMediaId, Followers, Following, Subscribers, ShowFollowers, ShowFollowing, ShowSubscribers, IFollow, FollowsMe, IsSelf}]} ->
                {ok, _, CoverRows} = db_equery(
                    Conn,
                    "SELECT id::text, fingerprint_sha256 FROM user_media "
                    "WHERE user_id = $1::uuid AND media_kind = 'cover' "
                    "ORDER BY sort_order ASC, created_at ASC LIMIT 5",
                    [to_bin(TargetUid)]
                ),
                Covers = [#{
                    id => list_to_binary(Cid),
                    url => <<"/api/v1/media/", (list_to_binary(Cid))/binary>>,
                    fingerprint_sha256 => Fp
                } || {Cid, Fp} <- CoverRows],
                AvatarUrl = case to_bin(AvatarMediaId) of
                    <<>> -> <<>>;
                    Aid -> <<"/api/v1/media/", Aid/binary>>
                end,
                RelState = case {IFollow, FollowsMe} of
                    {true, true} -> <<"friends">>;
                    {true, false} -> <<"following">>;
                    {false, true} -> <<"follow_back">>;
                    {false, false} -> <<"none">>
                end,
                {ok, #{
                    user_id => to_bin(TargetUid),
                    display_name => to_bin(DisplayName),
                    username => to_bin(Username),
                    custom_nickname => to_bin(CustomNickname),
                    bio => to_bin(Bio),
                    country_iso => to_bin(CountryIso),
                    avatar_url => AvatarUrl,
                    cover_images => Covers,
                    followers_count => Followers,
                    following_count => Following,
                    subscribers_count => Subscribers,
                    privacy_show_followers => ShowFollowers,
                    privacy_show_following => ShowFollowing,
                    privacy_show_subscribers => ShowSubscribers,
                    i_follow => IFollow,
                    follows_me => FollowsMe,
                    relationship_state => RelState,
                    is_self => IsSelf
                }};
            {ok, _, []} ->
                {error, not_found}
        end
    end).

list_profile_connections(UserId, Role, TargetUserId, Kind, Limit, Offset) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        {ok, _, Rows} = db_equery(
            Conn,
            "SELECT access_allowed, user_id, display_name, username, avatar_media_id, i_follow, follows_me "
            "FROM tf_list_profile_connections($1::uuid, $2::uuid, $3, $4, $5, $6)",
            [UserId, TargetUserId, Kind, EncKey, Limit, Offset]
        ),
        case Rows of
            [{false, _, _, _, _, _, _} | _] ->
                {error, privacy_restricted};
            _ ->
                Users = [begin
                    UidBin = to_bin(MemberId),
                    AvatarBin = to_bin(AvatarMediaId),
                    AvatarUrl = case AvatarBin of
                        <<>> -> <<>>;
                        Aid -> <<"/api/v1/media/", Aid/binary>>
                    end,
                    RelState = case {IFollow, FollowsMe} of
                        {true, true} -> <<"friends">>;
                        {true, false} -> <<"following">>;
                        {false, true} -> <<"follow_back">>;
                        {false, false} -> <<"none">>
                    end,
                    #{
                        user_id => UidBin,
                        display_name => to_bin(DisplayName),
                        username => to_bin(Username),
                        avatar_url => AvatarUrl,
                        i_follow => IFollow,
                        follows_me => FollowsMe,
                        relationship_state => RelState,
                        suggested => false
                    }
                end || {true, MemberId, DisplayName, Username, AvatarMediaId, IFollow, FollowsMe} <- Rows, to_bin(MemberId) =/= <<>>],
                {ok, Users}
        end
    end).

set_user_nickname(UserId, Role, TargetUserId, Nickname) ->
    SelfUid = to_bin(UserId),
    TargetBin = to_bin(TargetUserId),
    case string:lowercase(SelfUid) =:= string:lowercase(TargetBin) of
        true ->
            {error, cannot_nickname_self};
        false ->
            EncKey = telefam_crypto:encryption_key(),
            with_rls_tx(Role, SelfUid, undefined, fun(Conn) ->
                case string:trim(to_bin(Nickname)) of
                    <<>> ->
                        {ok, _} = db_equery(
                            Conn,
                            "DELETE FROM user_nicknames WHERE viewer_id = $1::uuid AND target_user_id = $2::uuid",
                            [SelfUid, TargetBin]
                        ),
                        {ok, <<>>};
                    CleanNick ->
                        {ok, 1} = db_equery(
                            Conn,
                            "INSERT INTO user_nicknames (viewer_id, target_user_id, nickname_encrypted, updated_at) "
                            "VALUES ($1::uuid, $2::uuid, pgp_sym_encrypt($3, $4), NOW()) "
                            "ON CONFLICT (viewer_id, target_user_id) DO UPDATE SET "
                            "nickname_encrypted = EXCLUDED.nickname_encrypted, updated_at = NOW()",
                            [SelfUid, TargetBin, CleanNick, EncKey]
                        ),
                        {ok, CleanNick}
                end
            end)
    end.

set_user_block(UserId, Role, TargetUserId, true) ->
    SelfUid = to_bin(UserId),
    TargetBin = to_bin(TargetUserId),
    case string:lowercase(SelfUid) =:= string:lowercase(TargetBin) of
        true ->
            {error, cannot_block_self};
        false ->
            with_rls_tx(Role, SelfUid, undefined, fun(Conn) ->
                {ok, _} = db_equery(
                    Conn,
                    "INSERT INTO user_blocks (blocker_id, blocked_id) VALUES ($1::uuid, $2::uuid) "
                    "ON CONFLICT (blocker_id, blocked_id) DO NOTHING",
                    [SelfUid, TargetBin]
                ),
                ok
            end)
    end;
set_user_block(UserId, Role, TargetUserId, false) ->
    SelfUid = to_bin(UserId),
    TargetBin = to_bin(TargetUserId),
    with_rls_tx(Role, SelfUid, undefined, fun(Conn) ->
        {ok, _} = db_equery(
            Conn,
            "DELETE FROM user_blocks WHERE blocker_id = $1::uuid AND blocked_id = $2::uuid",
            [SelfUid, TargetBin]
        ),
        ok
    end).

list_blocked_users(UserId, Role) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        {ok, _, Rows} = db_equery(
            Conn,
            "SELECT u.id::text, "
            "COALESCE(NULLIF(pgp_sym_decrypt(u.display_name_encrypted, $2), ''), 'telefamuser'), "
            "COALESCE(NULLIF(u.username, ''), 'telefamuser'), "
            "COALESCE(u.avatar_media_id::text, ''), "
            "EXTRACT(EPOCH FROM b.created_at)::bigint "
            "FROM user_blocks b JOIN users u ON u.id = b.blocked_id "
            "WHERE b.blocker_id = $1::uuid "
            "ORDER BY b.created_at DESC LIMIT 200",
            [UserId, EncKey]
        ),
        Blocked = [begin
            AvatarBin = to_bin(AvatarMediaId),
            AvatarUrl = case AvatarBin of
                <<>> -> <<>>;
                Aid -> <<"/api/v1/media/", Aid/binary>>
            end,
            #{
                user_id => to_bin(BlockedUid),
                display_name => to_bin(DisplayName),
                username => to_bin(Username),
                avatar_url => AvatarUrl,
                blocked_at_epoch => BlockedAt
            }
        end || {BlockedUid, DisplayName, Username, AvatarMediaId, BlockedAt} <- Rows],
        {ok, Blocked}
    end).

submit_user_report(UserId, Role, TargetUserId, Category, Details) ->
    SelfUid = to_bin(UserId),
    TargetBin = to_bin(TargetUserId),
    case string:lowercase(SelfUid) =:= string:lowercase(TargetBin) of
        true ->
            {error, cannot_report_self};
        false ->
            EncKey = telefam_crypto:encryption_key(),
            with_rls_tx(Role, SelfUid, undefined, fun(Conn) ->
                {ok, _, [{ReportId}]} = db_equery(
                    Conn,
                    "INSERT INTO user_reports (reporter_id, reported_user_id, category, details_encrypted, status) "
                    "VALUES ($1::uuid, $2::uuid, $3, pgp_sym_encrypt($4, $5), 'submitted') RETURNING id::text",
                    [SelfUid, TargetBin, Category, Details, EncKey]
                ),
                {ok, to_bin(ReportId)}
            end)
    end.

update_privacy_settings(UserId, Role, ShowFollowers, ShowFollowing, ShowSubscribers) ->
    EncKey = telefam_crypto:encryption_key(),
    FolScope = case ShowFollowers of true -> <<"anyone">>; false -> <<"nobody">> end,
    FingScope = case ShowFollowing of true -> <<"anyone">>; false -> <<"nobody">> end,
    SubsScope = case ShowSubscribers of true -> <<"anyone">>; false -> <<"nobody">> end,
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        {ok, 1} = db_equery(
            Conn,
            "UPDATE users SET "
            "privacy_show_followers = $2, "
            "privacy_show_following = $3, "
            "privacy_show_subscribers = $4, "
            "privacy_followers_scope = $5, "
            "privacy_following_scope = $6, "
            "privacy_subscribers_scope = $7, "
            "updated_at = NOW() "
            "WHERE id = $1::uuid AND is_active = TRUE AND deleted_requested_at IS NULL",
            [UserId, ShowFollowers, ShowFollowing, ShowSubscribers, FolScope, FingScope, SubsScope]
        ),
        read_profile_in_conn(Conn, UserId, EncKey)
    end).

update_all_settings(UserId, Role, S) ->
    EncKey = telefam_crypto:encryption_key(),
    FolScope = maps:get(privacy_followers_scope, S),
    FingScope = maps:get(privacy_following_scope, S),
    SubsScope = maps:get(privacy_subscribers_scope, S),
    ShowFollowers = (FolScope =/= <<"nobody">>),
    ShowFollowing = (FingScope =/= <<"nobody">>),
    ShowSubscribers = (SubsScope =/= <<"nobody">>),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        {ok, 1} = db_equery(
            Conn,
            "UPDATE users SET "
            "private_account = $2, "
            "privacy_view_profile = $3, "
            "privacy_message_request = $4, "
            "privacy_copy_messages = $5, "
            "privacy_download_media = $6, "
            "privacy_forward_messages = $7, "
            "privacy_screenshot_chats = $8, "
            "privacy_followers_scope = $9, "
            "privacy_following_scope = $10, "
            "privacy_subscribers_scope = $11, "
            "privacy_show_followers = $12, "
            "privacy_show_following = $13, "
            "privacy_show_subscribers = $14, "
            "privacy_online_indicator = $15, "
            "privacy_typing_indicator = $16, "
            "privacy_last_seen = $17, "
            "privacy_read_receipts = $18, "
            "privacy_delivery_status = $19, "
            "notif_push = $20, "
            "notif_email = $21, "
            "notif_sms = $22, "
            "pref_suggested_content = $23, "
            "pref_language = $24, "
            "pref_video_quality = $25, "
            "updated_at = NOW() "
            "WHERE id = $1::uuid AND is_active = TRUE AND deleted_requested_at IS NULL",
            [
                UserId,
                maps:get(private_account, S),
                maps:get(privacy_view_profile, S),
                maps:get(privacy_message_request, S),
                maps:get(privacy_copy_messages, S),
                maps:get(privacy_download_media, S),
                maps:get(privacy_forward_messages, S),
                maps:get(privacy_screenshot_chats, S),
                FolScope,
                FingScope,
                SubsScope,
                ShowFollowers,
                ShowFollowing,
                ShowSubscribers,
                maps:get(privacy_online_indicator, S),
                maps:get(privacy_typing_indicator, S),
                maps:get(privacy_last_seen, S),
                maps:get(privacy_read_receipts, S),
                maps:get(privacy_delivery_status, S),
                maps:get(notif_push, S),
                maps:get(notif_email, S),
                maps:get(notif_sms, S),
                maps:get(pref_suggested_content, S),
                maps:get(pref_language, S),
                maps:get(pref_video_quality, S)
            ]
        ),
        read_profile_in_conn(Conn, UserId, EncKey)
    end).

export_user_data(UserId, Role) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        case read_profile_in_conn(Conn, UserId, EncKey) of
            {ok, Profile} ->
                {ok, _, DeviceRows} = db_equery(
                    Conn,
                    "SELECT platform, app_version, is_trusted, EXTRACT(EPOCH FROM first_seen_at)::bigint, "
                    "EXTRACT(EPOCH FROM last_seen_at)::bigint "
                    "FROM user_devices WHERE user_id = $1::uuid AND revoked_at IS NULL",
                    [UserId]
                ),
                Devices = [#{
                    platform => Plat,
                    app_version => AppVer,
                    is_trusted => Trusted,
                    first_seen_epoch => FirstSeen,
                    last_seen_epoch => LastSeen
                } || {Plat, AppVer, Trusted, FirstSeen, LastSeen} <- DeviceRows],
                {ok, _, TicketRows} = db_equery(
                    Conn,
                    "SELECT id::text, kind, category, pgp_sym_decrypt(subject_encrypted, $2), "
                    "pgp_sym_decrypt(details_encrypted, $2), status, EXTRACT(EPOCH FROM created_at)::bigint "
                    "FROM support_tickets WHERE user_id = $1::uuid ORDER BY created_at DESC LIMIT 100",
                    [UserId, EncKey]
                ),
                Tickets = [#{
                    ticket_id => to_bin(Tid),
                    kind => Kind,
                    category => Cat,
                    subject => Subj,
                    details => Det,
                    status => Status,
                    created_at_epoch => CreatedAt
                } || {Tid, Kind, Cat, Subj, Det, Status, CreatedAt} <- TicketRows],
                {ok, _, BlockRows} = db_equery(
                    Conn,
                    "SELECT u.id::text, COALESCE(u.username, ''), EXTRACT(EPOCH FROM b.created_at)::bigint "
                    "FROM user_blocks b JOIN users u ON u.id = b.blocked_id "
                    "WHERE b.blocker_id = $1::uuid ORDER BY b.created_at DESC",
                    [UserId]
                ),
                Blocked = [#{
                    user_id => to_bin(Bid),
                    username => BUser,
                    blocked_at_epoch => Bat
                } || {Bid, BUser, Bat} <- BlockRows],
                {ok, #{
                    exported_at_epoch => erlang:system_time(second),
                    account => Profile,
                    devices => Devices,
                    blocked_accounts => Blocked,
                    support_tickets => Tickets
                }};
            Err ->
                Err
        end
    end).

get_auth_method_and_phone(UserId, Role) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "SELECT auth_method, COALESCE(pgp_sym_decrypt(phone_encrypted, $2), ''), phone_hmac "
            "FROM users WHERE id = $1::uuid AND is_active = TRUE AND deleted_requested_at IS NULL",
            [UserId, EncKey]
        ) of
            {ok, _, [{AuthMethod, PhonePlain, PhoneHmac}]} ->
                {ok, #{auth_method => AuthMethod, phone => PhonePlain, phone_hmac => PhoneHmac}};
            _ ->
                {error, not_found}
        end
    end).

verify_account_ownership_for_delete(UserId, DeviceHash, ProofMap, _Role) ->
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "SELECT auth_method, phone_hmac, COALESCE(pgp_sym_decrypt(phone_encrypted, $2), ''), google_sub_hmac, apple_sub_hmac "
            "FROM users WHERE id = $1::uuid AND is_active = TRUE AND deleted_requested_at IS NULL",
            [UserId, telefam_crypto:encryption_key()]
        ) of
            {ok, _, [{AuthMethod, PhoneHmac, PhonePlain, GoogleSubHmac, AppleSubHmac}]} ->
                verify_ownership_method(AuthMethod, PhoneHmac, PhonePlain, GoogleSubHmac, AppleSubHmac, DeviceHash, ProofMap);
            _ ->
                {error, user_not_found}
        end
    end).

verify_ownership_method(<<"phone">>, PhoneHmac, PhonePlain, _G, _A, DeviceHash, ProofMap) ->
    Otp = maps:get(<<"otp">>, ProofMap, <<>>),
    case {PhoneHmac, is_binary(Otp) andalso byte_size(Otp) =:= 6} of
        {null, _} -> {error, missing_phone};
        {_, false} -> {error, invalid_otp};
        {PH, true} ->
            Pepper = telefam_crypto:pepper(),
            SubmittedHash = telefam_crypto:hmac_sha256_bin(Pepper, <<PhonePlain/binary, ":", Otp/binary>>),
            verify_otp_challenge(PH, DeviceHash, SubmittedHash)
    end;
verify_ownership_method(<<"google">>, _P, _PP, GoogleSubHmac, _A, _DeviceHash, ProofMap) ->
    IdToken = maps:get(<<"id_token">>, ProofMap, <<>>),
    Nonce = maps:get(<<"nonce">>, ProofMap, <<>>),
    case telefam_google_verify:verify_google_id_token(IdToken, Nonce) of
        {ok, #{sub := Sub}} when is_binary(GoogleSubHmac) ->
            SubHmac = telefam_crypto:hmac_sha256_bin(telefam_crypto:pepper(), Sub),
            case telefam_crypto:constant_time_equals(GoogleSubHmac, SubHmac) of
                true -> ok;
                false -> {error, ownership_mismatch}
            end;
        _ ->
            {error, verification_failed}
    end;
verify_ownership_method(<<"apple">>, _P, _PP, _G, AppleSubHmac, _DeviceHash, ProofMap) ->
    IdToken = maps:get(<<"id_token">>, ProofMap, <<>>),
    Nonce = maps:get(<<"nonce">>, ProofMap, <<>>),
    case telefam_google_verify:verify_apple_id_token(IdToken, Nonce) of
        {ok, #{sub := Sub}} when is_binary(AppleSubHmac) ->
            SubHmac = telefam_crypto:hmac_sha256_bin(telefam_crypto:pepper(), Sub),
            case telefam_crypto:constant_time_equals(AppleSubHmac, SubHmac) of
                true -> ok;
                false -> {error, ownership_mismatch}
            end;
        _ ->
            {error, verification_failed}
    end.

schedule_account_deletion(UserId, Role, Reason) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        {ok, _, [{PurgeIso, PurgeEpoch}]} = db_equery(
            Conn,
            "UPDATE users SET "
            "deleted_requested_at = NOW(), "
            "scheduled_purge_at = NOW() + INTERVAL '30 days', "
            "deletion_reason_encrypted = pgp_sym_encrypt($2, $3), "
            "updated_at = NOW() "
            "WHERE id = $1::uuid AND is_active = TRUE "
            "RETURNING to_char(scheduled_purge_at AT TIME ZONE 'UTC', 'YYYY-MM-DD\"T\"HH24:MI:SS\"Z\"'), "
            "EXTRACT(EPOCH FROM scheduled_purge_at)::bigint",
            [UserId, Reason, EncKey]
        ),
        {ok, PurgeIso, PurgeEpoch}
    end),
    %% Revoke every active session & device binding under system_auth
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        _ = db_equery(
            Conn,
            "UPDATE user_sessions SET revoked_at = NOW(), revocation_reason = 'account_deleted' "
            "WHERE user_id = $1::uuid AND revoked_at IS NULL",
            [UserId]
        ),
        _ = db_equery(
            Conn,
            "UPDATE user_devices SET revoked_at = NOW() "
            "WHERE user_id = $1::uuid AND revoked_at IS NULL",
            [UserId]
        ),
        ok
    end).

purge_expired_accounts() ->
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        {ok, _, MediaRows} = db_equery(
            Conn,
            "SELECT m.storage_filename FROM user_media m "
            "JOIN users u ON u.id = m.user_id "
            "WHERE u.deleted_requested_at IS NOT NULL AND u.scheduled_purge_at IS NOT NULL AND u.scheduled_purge_at <= NOW()",
            []
        ),
        {ok, _, PurgedRows} = db_equery(
            Conn,
            "SELECT purged_user_id FROM tf_purge_expired_deleted_accounts()",
            []
        ),
        MediaFiles = [to_bin(F) || {F} <- MediaRows],
        PurgedIds = [to_bin(Uid) || {Uid} <- PurgedRows],
        {ok, PurgedIds, MediaFiles}
    end).

create_support_ticket(UserId, Role, Kind, Category, Subject, Details) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        {ok, _, [{TicketId, CreatedEpoch}]} = db_equery(
            Conn,
            "INSERT INTO support_tickets (user_id, kind, category, subject_encrypted, details_encrypted, status) "
            "VALUES ($1::uuid, $2, $3, pgp_sym_encrypt($4, $6), pgp_sym_encrypt($5, $6), 'open') "
            "RETURNING id::text, EXTRACT(EPOCH FROM created_at)::bigint",
            [UserId, Kind, Category, Subject, Details, EncKey]
        ),
        {ok, #{
            ticket_id => to_bin(TicketId),
            kind => Kind,
            category => Category,
            subject => Subject,
            details => Details,
            status => <<"open">>,
            created_at_epoch => CreatedEpoch
        }}
    end).

list_support_tickets(UserId, Role) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        {ok, _, Rows} = db_equery(
            Conn,
            "SELECT id::text, kind, category, pgp_sym_decrypt(subject_encrypted, $2), "
            "pgp_sym_decrypt(details_encrypted, $2), status, EXTRACT(EPOCH FROM created_at)::bigint "
            "FROM support_tickets WHERE user_id = $1::uuid ORDER BY created_at DESC LIMIT 100",
            [UserId, EncKey]
        ),
        Tickets = [#{
            ticket_id => to_bin(Tid),
            kind => Kind,
            category => Cat,
            subject => Subj,
            details => Det,
            status => Status,
            created_at_epoch => CreatedAt
        } || {Tid, Kind, Cat, Subj, Det, Status, CreatedAt} <- Rows],
        {ok, Tickets}
    end).

get_web_profile_preview(Username) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "SELECT display_name, username, bio FROM tf_get_web_profile_preview($1, $2)",
            [Username, EncKey]
        ) of
            {ok, _, [{DisplayName, Handle, Bio}]} ->
                {ok, #{
                    display_name => to_bin(DisplayName),
                    username => to_bin(Handle),
                    bio => to_bin(Bio)
                }};
            _ ->
                {error, not_found}
        end
    end).

log_audit(EventType, UserId, DeviceHash, IpHmac, PhoneHmac, Endpoint, {StatusCode, Outcome}) ->
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        UidParam = case UserId of undefined -> null; U -> U end,
        PhParam = case PhoneHmac of undefined -> null; P -> P end,
        {ok, 1} = db_equery(
            Conn,
            "INSERT INTO auth_audit_logs (event_type, user_id, device_id_hash, ip_hmac, phone_hmac, endpoint, http_status, outcome) "
            "VALUES ($1, $2::uuid, $3, $4, $5, $6, $7, $8)",
            [EventType, UidParam, DeviceHash, IpHmac, PhParam, Endpoint, StatusCode, Outcome]
        ),
        ok
    end).

%% ============================================================================
%% Post Creation, Media Asset Registry, Fingerprinting & Job Worker Queries
%% ============================================================================

register_uploaded_media_asset(UserId, Role, Kind, Meta, IdempotencyKey) ->
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        StorageName = maps:get(storage_filename, Meta),
        Mime = maps:get(mime_type, Meta),
        Ext = maps:get(canonical_ext, Meta),
        OrigSha = maps:get(original_sha256, Meta),
        ByteSize = maps:get(byte_size, Meta),
        InputPath = maps:get(input_path, Meta),
        TrimStart = maps:get(trim_start_ms, Meta, 0),
        TrimEnd = maps:get(trim_end_ms, Meta, 0),

        %% Check if exact original SHA-256 already exists (for match telemetry, NOT rejecting reupload)
        MatchedId = case db_equery(
            Conn,
            "SELECT id::text FROM media_assets WHERE original_sha256 = $1 ORDER BY created_at ASC LIMIT 1",
            [OrigSha]
        ) of
            {ok, _, [{ExistingId}]} -> ExistingId;
            _ -> null
        end,

        {ok, _, [{AssetId}]} = db_equery(
            Conn,
            "INSERT INTO media_assets (owner_user_id, media_kind, storage_filename, mime_type, canonical_ext, "
            "original_sha256, byte_size, reused_from_asset_id, processing_status) "
            "VALUES ($1::uuid, $2, $3, $4, $5, $6, $7, $8::uuid, 'processing') "
            "RETURNING id::text",
            [UserId, Kind, StorageName, Mime, Ext, OrigSha, ByteSize, MatchedId]
        ),

        case (Kind =:= <<"image">> orelse Kind =:= <<"video">>) of
            true ->
                _ = db_equery(
                    Conn,
                    "INSERT INTO media_processing_jobs (asset_id, user_id, idempotency_key, job_kind, input_path, declared_ext, trim_start_ms, trim_end_ms, status) "
                    "VALUES ($1::uuid, $2::uuid, $3, $4, $5, $6, $7, $8, 'queued') "
                    "ON CONFLICT (idempotency_key) DO NOTHING",
                    [AssetId, UserId, IdempotencyKey, Kind, InputPath, Ext, TrimStart, TrimEnd]
                );
            false ->
                _ = db_equery(
                    Conn,
                    "UPDATE media_assets SET processing_status = 'ready' WHERE id = $1::uuid",
                    [AssetId]
                )
        end,

        {ok, #{
            asset_id => to_bin(AssetId),
            media_kind => Kind,
            mime_type => Mime,
            byte_size => ByteSize,
            original_sha256 => OrigSha,
            matched_existing_asset_id => case MatchedId of null -> <<>>; M -> to_bin(M) end
        }}
    end).

create_post(UserId, Role, CleanPost, Attachments) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        Text = maps:get(text, CleanPost, <<>>),
        Desc = maps:get(description, CleanPost, <<>>),
        Hashtags = maps:get(hashtags, CleanPost, []),
        Audience = maps:get(audience, CleanPost, <<"public">>),
        FontId = maps:get(font_id, CleanPost, <<"plus_jakarta">>),
        FontSize = maps:get(font_size_sp, CleanPost, 18),
        TextColor = maps:get(text_color_hex, CleanPost, <<"#FFFFFF">>),
        IsBold = maps:get(is_bold, CleanPost, false),
        IsItalic = maps:get(is_italic, CleanPost, false),
        IsUnderline = maps:get(is_underline, CleanPost, false),
        BackgroundId = maps:get(background_id, CleanPost, <<"none">>),
        TrimStart = maps:get(trim_start_ms, CleanPost, 0),
        TrimEnd = maps:get(trim_end_ms, CleanPost, 0),

        HasAttachments = length(Attachments) > 0,
        InitialStage = case HasAttachments of
            true -> <<"processing">>;
            false -> <<"posted">>
        end,
        InitialPct = case HasAttachments of
            true -> 42;
            false -> 100
        end,

        {ok, _, [{PostId}]} = db_equery(
            Conn,
            "INSERT INTO posts (author_id, text_encrypted, description_encrypted, hashtags, audience, "
            "font_id, font_size_sp, text_color_hex, is_bold, is_italic, is_underline, background_id, "
            "trim_start_ms, trim_end_ms, publish_stage, progress_pct) "
            "VALUES ($1::uuid, pgp_sym_encrypt($2, $15), pgp_sym_encrypt($3, $15), $4::text[], $5, "
            "$6, $7, $8, $9, $10, $11, $12, $13, $14, $16, $17) "
            "RETURNING id::text",
            [
                UserId, Text, Desc, Hashtags, Audience,
                FontId, FontSize, TextColor, IsBold, IsItalic, IsUnderline, BackgroundId,
                TrimStart, TrimEnd, EncKey, InitialStage, InitialPct
            ]
        ),

        lists:foldl(fun(Att, Idx) ->
            AssetId = maps:get(asset_id, Att),
            ThumbAssetId = case maps:get(thumbnail_asset_id, Att, <<>>) of
                <<>> -> null;
                Tid -> Tid
            end,
            Caption = maps:get(caption, Att, <<>>),
            SelectedThumbIdx = maps:get(selected_thumb_index, Att, 0),

            {ok, _} = db_equery(
                Conn,
                "INSERT INTO post_media (post_id, asset_id, thumbnail_asset_id, position_index, caption_encrypted) "
                "VALUES ($1::uuid, $2::uuid, $3::uuid, $4, pgp_sym_encrypt($5, $6))",
                [PostId, AssetId, ThumbAssetId, Idx, Caption, EncKey]
            ),
            _ = db_equery(
                Conn,
                "INSERT INTO asset_references (target_kind, target_id, holder_kind, holder_id) "
                "VALUES ('media_asset', $1::uuid, 'post', $2::uuid) ON CONFLICT DO NOTHING",
                [AssetId, PostId]
            ),
            _ = db_equery(
                Conn,
                "UPDATE media_processing_jobs "
                "SET post_id = $1::uuid, trim_start_ms = $3, trim_end_ms = $4, "
                "selected_thumb_index = $5, custom_thumb_asset_id = $6::uuid, updated_at = NOW() "
                "WHERE asset_id = $2::uuid",
                [PostId, AssetId, TrimStart, TrimEnd, SelectedThumbIdx, ThumbAssetId]
            ),
            Idx + 1
        end, 0, Attachments),

        %% Check if all attachments are already ready (e.g. fast completion before /posts POST)
        FinalStage = case HasAttachments of
            false -> <<"posted">>;
            true ->
                case db_equery(
                    Conn,
                    "SELECT COUNT(*) FROM post_media pm JOIN media_assets ma ON ma.id = pm.asset_id "
                    "WHERE pm.post_id = $1::uuid AND ma.processing_status <> 'ready'",
                    [PostId]
                ) of
                    {ok, _, [{0}]} ->
                        _ = db_equery(Conn, "UPDATE posts SET publish_stage = 'posted', progress_pct = 100 WHERE id = $1::uuid", [PostId]),
                        <<"posted">>;
                    _ ->
                        <<"processing">>
                end
        end,

        {ok, #{
            post_id => to_bin(PostId),
            stage => FinalStage,
            progress_pct => case FinalStage of <<"posted">> -> 100; _ -> 42 end,
            hashtags => Hashtags,
            audience => Audience,
            background_id => BackgroundId
        }}
    end).

get_post_status(UserId, Role, PostId) ->
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "SELECT p.id::text, p.publish_stage, p.progress_pct, p.failure_code, "
            "COALESCE((SELECT COUNT(*) FROM post_media pm WHERE pm.post_id = p.id), 0) AS media_count, "
            "COALESCE((SELECT COUNT(*) FROM post_media pm JOIN image_fingerprints f ON f.asset_id = pm.asset_id WHERE pm.post_id = p.id), 0) AS img_fp_count, "
            "COALESCE((SELECT COUNT(*) FROM post_media pm JOIN video_frame_fingerprints vf ON vf.asset_id = pm.asset_id WHERE pm.post_id = p.id), 0) AS vid_fp_count, "
            "COALESCE((SELECT COUNT(*) FROM post_media pm JOIN media_variants mv ON mv.asset_id = pm.asset_id WHERE pm.post_id = p.id), 0) AS variant_count "
            "FROM posts p WHERE p.id = $1::uuid AND p.author_id = $2::uuid LIMIT 1",
            [PostId, UserId]
        ) of
            {ok, _, [{Pid, Stage, Pct, FailCode, MediaCnt, ImgFpCnt, VidFpCnt, VarCnt}]} ->
                {ok, #{
                    post_id => to_bin(Pid),
                    stage => to_bin(Stage),
                    progress_pct => Pct,
                    failure_code => to_bin(FailCode),
                    media_count => MediaCnt,
                    image_fingerprints_stored => ImgFpCnt,
                    video_frame_fingerprints_stored => VidFpCnt,
                    variants_ready => VarCnt
                }};
            _ ->
                {error, not_found}
        end
    end).

claim_next_media_job() ->
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "UPDATE media_processing_jobs "
            "SET status = 'processing', attempts = attempts + 1, locked_until = NOW() + INTERVAL '3 minutes', updated_at = NOW() "
            "WHERE id = ("
            "  SELECT id FROM media_processing_jobs "
            "  WHERE status = 'queued' OR (status = 'processing' AND locked_until < NOW() AND attempts < max_attempts) "
            "  ORDER BY created_at ASC LIMIT 1 FOR UPDATE SKIP LOCKED"
            ") "
            "RETURNING id::text, COALESCE(post_id::text, ''), asset_id::text, user_id::text, job_kind, input_path, declared_ext, trim_start_ms, trim_end_ms, attempts, max_attempts",
            []
        ) of
            {ok, _, [{JobId, PostId, AssetId, Uid, Kind, InputPath, Ext, TrimS, TrimE, Attempts, MaxAtt}]} ->
                {ok, #{
                    job_id => to_bin(JobId),
                    post_id => to_bin(PostId),
                    asset_id => to_bin(AssetId),
                    user_id => to_bin(Uid),
                    job_kind => to_bin(Kind),
                    input_path => to_bin(InputPath),
                    declared_ext => to_bin(Ext),
                    trim_start_ms => TrimS,
                    trim_end_ms => TrimE,
                    attempts => Attempts,
                    max_attempts => MaxAtt
                }};
            _ ->
                none
        end
    end).

mark_media_job_retry(JobId, PostId, ErrReason) ->
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        {ok, _, [{StatusOut}]} = db_equery(
            Conn,
            "UPDATE media_processing_jobs "
            "SET status = CASE WHEN attempts >= max_attempts THEN 'failed' ELSE 'queued' END, "
            "last_error = $2, locked_until = NOW() + INTERVAL '10 seconds', updated_at = NOW() "
            "WHERE id = $1::uuid RETURNING status",
            [JobId, ErrReason]
        ),
        case {to_bin(StatusOut), PostId} of
            {<<"failed">>, <<>>} -> ok;
            {<<"failed">>, Pid} ->
                _ = db_equery(
                    Conn,
                    "UPDATE posts SET publish_stage = 'failed', failure_code = $2, updated_at = NOW() WHERE id = $1::uuid",
                    [Pid, ErrReason]
                ),
                ok;
            _ -> ok
        end
    end).

complete_media_job_image(JobId, AssetId, ResMap) ->
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        ProcSha = maps:get(<<"processed_sha256">>, ResMap, <<>>),
        DHash = maps:get(<<"dhash64">>, ResMap, <<>>),
        PHash = maps:get(<<"phash64">>, ResMap, <<>>),
        Width = maps:get(<<"width">>, ResMap, 0),
        Height = maps:get(<<"height">>, ResMap, 0),
        Bytes = maps:get(<<"byte_size">>, ResMap, 0),
        OutFile = filename:basename(binary_to_list(maps:get(<<"output_file">>, ResMap, <<"normalized.jpg">>))),
        RelName = list_to_binary(binary_to_list(AssetId) ++ "/" ++ OutFile),

        %% Search image_fingerprints for exact or perceptual match (store without rejecting reupload!)
        {MatchedId, SimPct} = case db_equery(
            Conn,
            "SELECT asset_id::text, CASE WHEN sha256_hex = $1 THEN 100 WHEN phash64_hex = $2 THEN 96 ELSE 90 END "
            "FROM image_fingerprints WHERE asset_id <> $4::uuid AND (sha256_hex = $1 OR phash64_hex = $2 OR dhash64_hex = $3) "
            "ORDER BY created_at ASC LIMIT 1",
            [ProcSha, PHash, DHash, AssetId]
        ) of
            {ok, _, [{MId, Pct}]} -> {MId, Pct};
            _ -> {null, 100}
        end,

        _ = db_equery(
            Conn,
            "INSERT INTO image_fingerprints (asset_id, sha256_hex, dhash64_hex, phash64_hex, matched_asset_id, similarity_pct) "
            "VALUES ($1::uuid, $2, $3, $4, $5::uuid, $6) "
            "ON CONFLICT (asset_id) DO UPDATE SET sha256_hex = EXCLUDED.sha256_hex, dhash64_hex = EXCLUDED.dhash64_hex, "
            "phash64_hex = EXCLUDED.phash64_hex, matched_asset_id = EXCLUDED.matched_asset_id, similarity_pct = EXCLUDED.similarity_pct",
            [AssetId, ProcSha, DHash, PHash, MatchedId, SimPct]
        ),

        _ = db_equery(
            Conn,
            "UPDATE media_assets SET storage_filename = $2, processed_sha256 = $3, width = $4, height = $5, "
            "byte_size = $6, processing_status = 'ready' WHERE id = $1::uuid",
            [AssetId, RelName, ProcSha, Width, Height, Bytes]
        ),

        _ = db_equery(
            Conn,
            "UPDATE media_processing_jobs SET status = 'completed', updated_at = NOW() WHERE id = $1::uuid",
            [JobId]
        ),
        sync_parent_posts_progress(Conn, AssetId),
        ok
    end).

complete_media_job_video(JobId, AssetId, ResMap) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(<<"system_auth">>, undefined, undefined, fun(Conn) ->
        Codec = maps:get(<<"codec">>, ResMap, <<"h264">>),
        Width = maps:get(<<"width">>, ResMap, 0),
        Height = maps:get(<<"height">>, ResMap, 0),
        DurationMs = maps:get(<<"duration_ms">>, ResMap, 0),
        VideoStreamFile = filename:basename(binary_to_list(maps:get(<<"video_stream_file">>, ResMap, <<"video_stream.mp4">>))),
        RelVideo = list_to_binary(binary_to_list(AssetId) ++ "/" ++ VideoStreamFile),
        HlsMaster = list_to_binary(binary_to_list(AssetId) ++ "/" ++ filename:basename(binary_to_list(maps:get(<<"hls_master">>, ResMap, <<"master.m3u8">>)))),
        DashMpd = list_to_binary(binary_to_list(AssetId) ++ "/" ++ filename:basename(binary_to_list(maps:get(<<"dash_mpd">>, ResMap, <<"manifest.mpd">>)))),

        %% Audio asset separation & fingerprint reuse (never duplicate identical audio tracks)
        AudioAssetId = case maps:get(<<"has_audio">>, ResMap, false) of
            true ->
                AudioSha = maps:get(<<"audio_sha256">>, ResMap, <<>>),
                AudioFp = maps:get(<<"audio_fp64">>, ResMap, <<>>),
                AudioBytes = maps:get(<<"audio_byte_size">>, ResMap, 0),
                AudioBase = filename:basename(binary_to_list(maps:get(<<"audio_stream_file">>, ResMap, <<"audio_stream.m4a">>))),
                RelAudio = list_to_binary(binary_to_list(AssetId) ++ "/" ++ AudioBase),
                ReuseOrNewAudioId = case db_equery(
                    Conn,
                    "SELECT id::text FROM audio_assets WHERE audio_sha256 = $1 OR acoustic_fp64 = $2 LIMIT 1",
                    [AudioSha, AudioFp]
                ) of
                    {ok, _, [{ExistingAudioId}]} ->
                        ExistingAudioId;
                    _ ->
                        {ok, _, [{NewAudioId}]} = db_equery(
                            Conn,
                            "INSERT INTO audio_assets (audio_sha256, acoustic_fp64, storage_filename, mime_type, codec_name, duration_ms, byte_size) "
                            "VALUES ($1, $2, $3, 'audio/mp4', 'aac', $4, $5) "
                            "ON CONFLICT (audio_sha256) DO UPDATE SET acoustic_fp64 = EXCLUDED.acoustic_fp64 "
                            "RETURNING id::text",
                            [AudioSha, AudioFp, RelAudio, DurationMs, AudioBytes]
                        ),
                        NewAudioId
                end,
                _ = db_equery(
                    Conn,
                    "INSERT INTO asset_references (target_kind, target_id, holder_kind, holder_id) "
                    "VALUES ('audio_asset', $1::uuid, 'media_asset', $2::uuid) ON CONFLICT DO NOTHING",
                    [ReuseOrNewAudioId, AssetId]
                ),
                ReuseOrNewAudioId;
            false ->
                null
        end,

        %% Store responsive verified video variants
        Variants = maps:get(<<"variants">>, ResMap, []),
        lists:foreach(fun(Var) ->
            QLabel = maps:get(<<"quality">>, Var, <<"360p">>),
            VW = maps:get(<<"width">>, Var, Width),
            VH = maps:get(<<"height">>, Var, Height),
            VBytes = maps:get(<<"byte_size">>, Var, 0),
            VFile = filename:basename(binary_to_list(maps:get(<<"file">>, Var, <<"variant.mp4">>))),
            HlsFile = filename:basename(binary_to_list(maps:get(<<"hls_playlist">>, Var, <<>>))),
            RelVar = list_to_binary(binary_to_list(AssetId) ++ "/" ++ VFile),
            RelHls = list_to_binary(binary_to_list(AssetId) ++ "/" ++ HlsFile),
            _ = db_equery(
                Conn,
                "INSERT INTO media_variants (asset_id, quality_label, storage_filename, hls_playlist_filename, width, height, byte_size, verified) "
                "VALUES ($1::uuid, $2, $3, $4, $5, $6, $7, TRUE) "
                "ON CONFLICT (asset_id, quality_label) DO UPDATE SET storage_filename = EXCLUDED.storage_filename, byte_size = EXCLUDED.byte_size",
                [AssetId, QLabel, RelVar, RelHls, VW, VH, VBytes]
            )
        end, Variants),

        %% Store frame-level cryptographic + perceptual hashes & partial match candidate links
        Frames = maps:get(<<"frame_fingerprints">>, ResMap, []),
        lists:foreach(fun(Frame) ->
            FIdx = maps:get(<<"frame_index">>, Frame, 0),
            TsMs = maps:get(<<"timestamp_ms">>, Frame, 0),
            FSha = maps:get(<<"sha256">>, Frame, <<>>),
            FDHash = maps:get(<<"dhash64">>, Frame, <<>>),
            FPHash = maps:get(<<"phash64">>, Frame, <<>>),
            MatchedFrameAsset = case db_equery(
                Conn,
                "SELECT asset_id::text FROM video_frame_fingerprints "
                "WHERE asset_id <> $1::uuid AND (frame_sha256 = $2 OR phash64_hex = $3) LIMIT 1",
                [AssetId, FSha, FPHash]
            ) of
                {ok, _, [{MatchAid}]} -> MatchAid;
                _ -> null
            end,
            _ = db_equery(
                Conn,
                "INSERT INTO video_frame_fingerprints (asset_id, frame_index, timestamp_ms, frame_sha256, dhash64_hex, phash64_hex, matched_asset_id) "
                "VALUES ($1::uuid, $2, $3, $4, $5, $6, $7::uuid)",
                [AssetId, FIdx, TsMs, FSha, FDHash, FPHash, MatchedFrameAsset]
            )
        end, Frames),

        %% Embedded subtitles or automatic transcript reuse from matching audio_asset_id
        case maps:get(<<"has_subtitles">>, ResMap, false) of
            true ->
                SubFile = binary_to_list(maps:get(<<"subtitles_file">>, ResMap, <<>>)),
                case file:read_file(SubFile) of
                    {ok, VttBin} ->
                        _ = db_equery(
                            Conn,
                            "INSERT INTO media_transcripts (asset_id, audio_asset_id, language_code, source_type, vtt_content_encrypted) "
                            "VALUES ($1::uuid, $2::uuid, 'en', 'embedded', pgp_sym_encrypt($3, $4)) "
                            "ON CONFLICT (asset_id, language_code) DO NOTHING",
                            [AssetId, AudioAssetId, VttBin, EncKey]
                        );
                    _ -> ok
                end;
            false when AudioAssetId =/= null ->
                _ = db_equery(
                    Conn,
                    "INSERT INTO media_transcripts (asset_id, audio_asset_id, language_code, source_type, vtt_content_encrypted, scene_descriptions_json) "
                    "SELECT $1::uuid, $2::uuid, mt.language_code, 'reused_audio', mt.vtt_content_encrypted, mt.scene_descriptions_json "
                    "FROM media_transcripts mt WHERE mt.audio_asset_id = $2::uuid LIMIT 1 "
                    "ON CONFLICT (asset_id, language_code) DO NOTHING",
                    [AssetId, AudioAssetId]
                );
            _ -> ok
        end,

        _ = db_equery(
            Conn,
            "UPDATE media_assets SET storage_filename = $2, codec_name = $3, width = $4, height = $5, "
            "duration_ms = $6, audio_asset_id = $7::uuid, hls_master_filename = $8, dash_mpd_filename = $9, "
            "processing_status = 'ready' WHERE id = $1::uuid",
            [AssetId, RelVideo, Codec, Width, Height, DurationMs, AudioAssetId, HlsMaster, DashMpd]
        ),

        _ = db_equery(
            Conn,
            "UPDATE media_processing_jobs SET status = 'completed', updated_at = NOW() WHERE id = $1::uuid",
            [JobId]
        ),
        sync_parent_posts_progress(Conn, AssetId),
        ok
    end).

sync_parent_posts_progress(Conn, AssetId) ->
    {ok, _, PostRows} = db_equery(
        Conn,
        "SELECT DISTINCT post_id::text FROM post_media WHERE asset_id = $1::uuid",
        [AssetId]
    ),
    lists:foreach(fun({Pid}) ->
        case db_equery(
            Conn,
            "SELECT COUNT(*), SUM(CASE WHEN ma.processing_status = 'ready' THEN 1 ELSE 0 END) "
            "FROM post_media pm JOIN media_assets ma ON ma.id = pm.asset_id "
            "WHERE pm.post_id = $1::uuid",
            [Pid]
        ) of
            {ok, _, [{Total, Ready}]} when Total > 0, Ready >= Total ->
                _ = db_equery(
                    Conn,
                    "UPDATE posts SET publish_stage = 'posted', progress_pct = 100, updated_at = NOW() WHERE id = $1::uuid",
                    [Pid]
                );
            {ok, _, [{Total, Ready}]} when Total > 0 ->
                Pct = 40 + trunc((Ready * 55) / Total),
                _ = db_equery(
                    Conn,
                    "UPDATE posts SET publish_stage = 'processing', progress_pct = $2, updated_at = NOW() WHERE id = $1::uuid",
                    [Pid, Pct]
                );
            _ -> ok
        end
    end, PostRows).

get_media_asset_for_recombine(UserId, Role, AssetId) ->
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "SELECT ma.storage_filename, COALESCE(aa.storage_filename, '') "
            "FROM media_assets ma LEFT JOIN audio_assets aa ON aa.id = ma.audio_asset_id "
            "WHERE ma.id = $1::uuid LIMIT 1",
            [AssetId]
        ) of
            {ok, _, [{VideoFile, AudioFile}]} when byte_size(AudioFile) > 0 ->
                {ok, to_bin(VideoFile), to_bin(AudioFile)};
            _ ->
                {error, not_found}
        end
    end).

save_recombined_video(UserId, Role, AssetId, RecombinedRelPath) ->
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        _ = db_equery(
            Conn,
            "INSERT INTO media_variants (asset_id, quality_label, storage_filename, verified) "
            "VALUES ($1::uuid, 'original', $2, TRUE) "
            "ON CONFLICT (asset_id, quality_label) DO UPDATE SET storage_filename = EXCLUDED.storage_filename",
            [AssetId, RecombinedRelPath]
        ),
        ok
    end).

get_asset_subtitles(UserId, Role, AssetId) ->
    EncKey = telefam_crypto:encryption_key(),
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        case db_equery(
            Conn,
            "SELECT language_code, source_type, pgp_sym_decrypt(vtt_content_encrypted, $2) "
            "FROM media_transcripts WHERE asset_id = $1::uuid ORDER BY created_at ASC LIMIT 5",
            [AssetId, EncKey]
        ) of
            {ok, _, Rows} when Rows =/= [] ->
                Tracks = [#{
                    language => to_bin(Lang),
                    source => to_bin(Src),
                    vtt => to_bin(Vtt)
                } || {Lang, Src, Vtt} <- Rows],
                {ok, Tracks};
            _ ->
                {ok, []}
        end
    end).

search_fingerprints(UserId, Role, QueryHex, Kind) ->
    with_rls_tx(Role, UserId, undefined, fun(Conn) ->
        case Kind of
            <<"audio">> ->
                {ok, _, Rows} = db_equery(
                    Conn,
                    "SELECT id::text, audio_sha256, acoustic_fp64, duration_ms FROM audio_assets "
                    "WHERE audio_sha256 = $1 OR acoustic_fp64 = $1 LIMIT 20",
                    [QueryHex]
                ),
                {ok, [#{asset_id => to_bin(Id), sha256 => to_bin(S), fp64 => to_bin(F), duration_ms => D} || {Id, S, F, D} <- Rows]};
            <<"video_frame">> ->
                {ok, _, Rows} = db_equery(
                    Conn,
                    "SELECT asset_id::text, frame_index, timestamp_ms, phash64_hex, dhash64_hex FROM video_frame_fingerprints "
                    "WHERE frame_sha256 = $1 OR phash64_hex = $1 OR dhash64_hex = $1 LIMIT 30",
                    [QueryHex]
                ),
                {ok, [#{asset_id => to_bin(Id), frame_index => Fi, timestamp_ms => Ts, phash64 => to_bin(P), dhash64 => to_bin(D)} || {Id, Fi, Ts, P, D} <- Rows]};
            _ ->
                {ok, _, Rows} = db_equery(
                    Conn,
                    "SELECT asset_id::text, sha256_hex, phash64_hex, dhash64_hex, COALESCE(matched_asset_id::text, ''), similarity_pct "
                    "FROM image_fingerprints WHERE sha256_hex = $1 OR phash64_hex = $1 OR dhash64_hex = $1 LIMIT 30",
                    [QueryHex]
                ),
                {ok, [#{asset_id => to_bin(Id), sha256 => to_bin(S), phash64 => to_bin(P), dhash64 => to_bin(D), matched_asset_id => to_bin(M), similarity_pct => Sim} || {Id, S, P, D, M, Sim} <- Rows]}
        end
    end).
