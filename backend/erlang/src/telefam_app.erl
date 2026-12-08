-module(telefam_app).
-behaviour(application).

-export([start/2, stop/1]).

start(_StartType, _StartArgs) ->
    telefam_crypto:init_ets(),
    telefam_rate_limiter:init_ets(),
    telefam_google_verify:init_ets(),
    Dispatch = cowboy_router:compile([
        {'_', [
            {"/health", telefam_auth_handler, #{action => health}},
            {"/api/v1/auth/otp/send", telefam_auth_handler, #{action => otp_send}},
            {"/api/v1/auth/otp/verify", telefam_auth_handler, #{action => otp_verify}},
            {"/api/v1/auth/google/verify", telefam_auth_handler, #{action => google_verify}},
            {"/api/v1/auth/apple/verify", telefam_auth_handler, #{action => apple_verify}},
            {"/api/v1/auth/session/refresh", telefam_auth_handler, #{action => refresh}},
            {"/api/v1/auth/logout", telefam_auth_handler, #{action => logout}},
            {"/api/v1/auth/me", telefam_auth_handler, #{action => me}},
            {"/api/v1/profile/me", telefam_profile_handler, #{action => profile_get_or_put}},
            {"/api/v1/profile/update", telefam_profile_handler, #{action => profile_update}},
            {"/api/v1/profile/phone/verify-link", telefam_profile_handler, #{action => phone_verify_link}},
            {"/api/v1/profile/media/avatar", telefam_profile_handler, #{action => media_upload_avatar}},
            {"/api/v1/profile/media/cover", telefam_profile_handler, #{action => media_upload_cover}},
            {"/api/v1/profile/media/cover/:media_id", telefam_profile_handler, #{action => media_delete_cover}},
            {"/api/v1/community/users", telefam_community_handler, #{action => community_list}},
            {"/api/v1/community/follow", telefam_community_handler, #{action => community_follow}},
            {"/api/v1/profile/user/:target", telefam_public_profile_handler, #{action => public_profile}},
            {"/api/v1/profile/user/:target/connections", telefam_public_profile_handler, #{action => profile_connections}},
            {"/api/v1/profile/nickname", telefam_public_profile_handler, #{action => set_nickname}},
            {"/api/v1/profile/block", telefam_public_profile_handler, #{action => block_user}},
            {"/api/v1/profile/block/:target_id", telefam_public_profile_handler, #{action => unblock_user}},
            {"/api/v1/profile/blocked", telefam_public_profile_handler, #{action => list_blocked}},
            {"/api/v1/profile/report", telefam_public_profile_handler, #{action => report_user}},
            {"/api/v1/profile/privacy", telefam_public_profile_handler, #{action => update_privacy}},
            {"/api/v1/settings/all", telefam_settings_handler, #{action => settings_all}},
            {"/api/v1/account/data-export", telefam_settings_handler, #{action => data_export}},
            {"/api/v1/account/delete/send-otp", telefam_settings_handler, #{action => delete_send_otp}},
            {"/api/v1/account/delete/verify-and-schedule", telefam_settings_handler, #{action => delete_account}},
            {"/api/v1/support/tickets", telefam_settings_handler, #{action => support_tickets}},
            {"/api/v1/media/upload", telefam_post_handler, #{action => media_upload}},
            {"/api/v1/media/recombine", telefam_post_handler, #{action => media_recombine}},
            {"/api/v1/media/asset/:asset_id/subtitles", telefam_post_handler, #{action => asset_subtitles}},
            {"/api/v1/media/fingerprints/search", telefam_post_handler, #{action => fingerprint_search}},
            {"/api/v1/media/:media_id", telefam_profile_handler, #{action => media_fetch}},
            {"/api/v1/posts", telefam_post_handler, #{action => create_post}},
            {"/api/v1/posts/:post_id/status", telefam_post_handler, #{action => post_status}},
            {"/u/:username", telefam_web_profile_handler, #{}},
            {"/profile/:username", telefam_web_profile_handler, #{}},
            {"/:handle", telefam_web_profile_handler, #{}}
        ]}
    ]),
    Port = case os:getenv("PORT") of
        false -> application:get_env(telefam_auth, http_port, 8443);
        PortStr -> list_to_integer(PortStr)
    end,
    TransportOpts = #{
        socket_opts => [{port, Port}],
        max_connections => 16384,
        num_acceptors => 128
    },
    ProtoOpts = #{
        env => #{dispatch => Dispatch},
        request_timeout => 180000,
        idle_timeout => 60000,
        max_keepalive => 100
    },
    case {os:getenv("TLS_CERT_FILE"), os:getenv("TLS_KEY_FILE")} of
        {CertFile, KeyFile} when is_list(CertFile), is_list(KeyFile), CertFile =/= "", KeyFile =/= "" ->
            TlsOpts = TransportOpts#{
                socket_opts => [
                    {port, Port},
                    {certfile, CertFile},
                    {keyfile, KeyFile},
                    {versions, ['tlsv1.3', 'tlsv1.2']}
                ]
            },
            {ok, _} = cowboy:start_tls(telefam_https, TlsOpts, ProtoOpts);
        _ ->
            {ok, _} = cowboy:start_clear(telefam_http, TransportOpts, ProtoOpts)
    end,
    telefam_sup:start_link().

stop(_State) ->
    ok.
