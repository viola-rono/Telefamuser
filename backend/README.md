# Telefam backend

The backend consists of an Erlang/Cowboy API, PostgreSQL, and a C++ media-processing CLI. The root `Dockerfile` builds both executable components and includes FFmpeg and the Python image sanitizer in the runtime image.

## Build

From the repository root:

```sh
(cd backend/erlang && rebar3 release)
cmake -S backend/media_processor -B /tmp/telefam-media-build -DCMAKE_BUILD_TYPE=Release
cmake --build /tmp/telefam-media-build --parallel 2
```

The container uses Erlang/OTP 27. The initial native build was also validated on OTP 25, CMake 3.28, and GCC 13. `rebar3 eunit` currently discovers no tests; a successful build is not a full application acceptance test.

## Railway deployment

Deploy from the repository root, not from `backend/erlang`, because the Dockerfile also copies `shared/cpp`. The Railway service uses the root `Dockerfile`, listens on `PORT=8080`, and checks `GET /health`. A healthy response is `{"status":"ok"}`. This route checks the HTTP server, not database readiness; verify database access separately.

The application expects underscore-separated database names, which differ from Railway's generated PostgreSQL variable names. Set these reference values on the `backend` service when the database service is named `Postgres`:

```text
PG_HOST=${{Postgres.PGHOST}}
PG_PORT=${{Postgres.PGPORT}}
PG_DATABASE=${{Postgres.PGDATABASE}}
PG_USER=telefam_app
PG_IP_FAMILY=inet6
PORT=8080
```

`PG_IP_FAMILY=inet6` enables IPv6 sockets for Railway private networking. Omit it for the default IPv4 connection behavior. The application database connection must remain on the Railway private network; no public database endpoint is necessary.

Set `PG_PASSWORD` to the generated password of the restricted `telefam_app` database role, **not** the administrative `Postgres.PGPASSWORD`. Also configure independent random `TELEFAM_HMAC_PEPPER` and `TELEFAM_DATA_KEY` values. Keep all three in Railway variables or a secure secret store, never in the repository. Back up the encryption secrets securely: changing them can make existing encrypted data or HMAC identifiers unusable.

The initial deployment sets `ERL_FLAGS=+S 2:2` to bound Erlang scheduler threads. Adjust resources and connection-pool sizing to the production workload.

Attach a persistent volume at `/var/lib/telefam/media` and set both `TELEFAM_MEDIA_ROOT` and `MEDIA_STORAGE_DIR` to this directory. The Docker image configures the native CLI path. Media volume data and the database require their own backup policy; Git is not a data backup.

After linking a project and service:

```sh
railway up --service backend --ci
railway domain --service backend --port 8080
```

A CLI upload does not itself enable GitHub auto-deployment. Connect the repository separately through the Railway GitHub integration when authorized, and verify that Railway can access the repository.

## Initialize a new PostgreSQL database

Use a database administrator to install extensions and create schema objects. Do not initialize through the restricted application role. From an authenticated, secure connection, apply the repository schema atomically:

```sh
psql "$ADMIN_DATABASE_URL" -X -v ON_ERROR_STOP=1 --single-transaction \
  -f backend/postgres/schema.sql
```

Set a newly generated password for `telefam_app` through a secure administrative connection, then store that same password as the backend's `PG_PASSWORD`. The application role must not have `SUPERUSER` or `BYPASSRLS`. Some existing `SECURITY DEFINER` functions assume their administrative owner bypasses forced RLS; keep schema ownership separate from the runtime login.

For private-only Railway PostgreSQL, use `railway connect Postgres --tunnel-only` and a local database client rather than publishing a public database port. Do not copy connection URLs or passwords into shell transcripts or Git.

At minimum, verify application-role login, the `pgcrypto` and `uuid-ossp` extensions, table access under the appropriate `app.current_role`, and execution of `tf_list_community_members`. Schema application is not a substitute for testing authenticated write paths, media operations, or account deletion with realistic fixtures.

## Authentication configuration

Set `GOOGLE_WEB_CLIENT_ID` to the real OAuth web client ID before accepting Google sign-in, and configure `APPLE_BUNDLE_ID` for the actual Apple app. Do not treat a responding health endpoint as proof that external sign-in or OTP delivery is configured. Provider credentials and end-to-end mobile authentication require separate validation.
