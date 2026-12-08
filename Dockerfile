FROM erlang:27-alpine AS build

RUN apk add --no-cache build-base cmake rebar3

WORKDIR /src
COPY backend/erlang ./backend/erlang
COPY backend/media_processor ./backend/media_processor
COPY shared/cpp ./shared/cpp

WORKDIR /src/backend/erlang
RUN rebar3 release

WORKDIR /src
RUN cmake -S backend/media_processor -B /tmp/telefam-media-build -DCMAKE_BUILD_TYPE=Release \
    && cmake --build /tmp/telefam-media-build --parallel 2

FROM erlang:27-alpine AS runtime

RUN apk add --no-cache ca-certificates ffmpeg python3 py3-pillow su-exec \
    && addgroup -S telefam \
    && adduser -S -D -H -u 10001 -G telefam -s /sbin/nologin telefam \
    && mkdir -p /var/lib/telefam/media

COPY --from=build /src/backend/erlang/_build/default/rel/telefam_auth /opt/telefam
COPY --from=build /tmp/telefam-media-build/telefam_media_cli /opt/telefam/lib/telefam_auth-1.0.0/priv/telefam_media_cli
RUN chmod 0755 /opt/telefam/lib/telefam_auth-1.0.0/priv/telefam_media_cli

ENV PORT=8080 \
    TELEFAM_MEDIA_ROOT=/var/lib/telefam/media \
    MEDIA_STORAGE_DIR=/var/lib/telefam/media \
    TELEFAM_MEDIA_CLI=/opt/telefam/lib/telefam_auth-1.0.0/priv/telefam_media_cli

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 CMD sh -c 'wget -q -O /dev/null "http://127.0.0.1:${PORT:-8080}/health" || exit 1'

CMD ["/bin/sh", "-c", "mkdir -p /var/lib/telefam/media && if [ \"$(stat -c '%u' /var/lib/telefam/media)\" != '10001' ]; then chown -R 10001:10001 /var/lib/telefam/media; fi && exec su-exec telefam /opt/telefam/bin/telefam_auth foreground"]
