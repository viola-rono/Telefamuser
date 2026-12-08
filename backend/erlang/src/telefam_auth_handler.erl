-module(telefam_auth_handler).

-export([init/2]).

init(Req0, #{action := Action} = State) ->
    PeerIp = format_ip(cowboy_req:peer(Req0)),
    IpHmac = telefam_crypto:hmac_sha256_bin(telefam_crypto:pepper(), PeerIp),
    IpHmacHex = telefam_crypto:hmac_sha256_hex(telefam_crypto:pepper(), PeerIp),
    case telefam_rate_limiter:check_burst(IpHmacHex) of
        {error, burst_limited} ->
            reply_json(Req0, 429, #{error => <<"rate_limited">>}, State);
        ok ->
            handle_action(Action, Req0, IpHmac, IpHmacHex, State)
    end.

handle_action(health, Req0, _IpHmac, _IpHmacHex, State) ->
    reply_json(Req0, 200, #{status => <<"ok">>}, State);

handle_action(Action, Req0, IpHmac, IpHmacHex, State) ->
    DeviceId = cowboy_req:header(<<"x-device-id">>, Req0, <<>>),
    TsHeader = cowboy_req:header(<<"x-telefam-timestamp">>, Req0, <<>>),
    NonceHeader = cowboy_req:header(<<"x-telefam-nonce">>, Req0, <<>>),
    Platform = validate_platform(cowboy_req:header(<<"x-platform">>, Req0, <<"android">>)),
    case {byte_size(DeviceId) >= 12, telefam_crypto:verify_and_record_nonce(TsHeader, NonceHeader)} of
        {false, _} ->
            reply_json(Req0, 400, #{error => <<"invalid_device_binding">>}, State);
        {true, {error, _}} ->
            reply_json(Req0, 401, #{error => <<"invalid_request_window">>}, State);
        {true, ok} ->
            DeviceHash = telefam_crypto:sha256_bin(DeviceId),
            DeviceHashHex = telefam_crypto:sha256_hex(DeviceId),
            dispatch_verified(Action, Req0, DeviceHash, DeviceHashHex, IpHmac, IpHmacHex, Platform, State)
    end.

dispatch_verified(otp_send, Req0, DeviceHash, DeviceHashHex, IpHmac, IpHmacHex, _Platform, State) ->
    {ok, Body, Req1} = read_limited_body(Req0),
    case decode_json(Body) of
        {ok, #{<<"phone_e164">> := Phone}} when is_binary(Phone) ->
            case validate_e164(Phone) of
                true ->
                    Pepper = telefam_crypto:pepper(),
                    PhoneHmac = telefam_crypto:hmac_sha256_bin(Pepper, Phone),
                    PhoneHmacHex = telefam_crypto:hmac_sha256_hex(Pepper, Phone),
                    case telefam_rate_limiter:check_otp_limit(DeviceHashHex, IpHmacHex, PhoneHmacHex) of
                        {true, false, ResendSec} ->
                            Otp = telefam_crypto:generate_otp(),
                            OtpHash = telefam_crypto:hmac_sha256_bin(Pepper, <<Phone/binary, ":", Otp/binary>>),
                            ok = telefam_db:create_otp_challenge(PhoneHmac, DeviceHash, IpHmac, OtpHash),
                            %% Integrate SMS gateway dispatch here in production via env SMS_GATEWAY_URL
                            telefam_db:log_audit(<<"otp_send">>, undefined, DeviceHash, IpHmac, PhoneHmac, <<"/api/v1/auth/otp/send">>, {200, <<"success">>}),
                            reply_json(Req1, 200, #{
                                status => <<"sent">>,
                                resend_after_seconds => ResendSec,
                                in_hourly_cooldown => false
                            }, State);
                        {false, InHourly, RetryAfter} ->
                            telefam_db:log_audit(<<"otp_send">>, undefined, DeviceHash, IpHmac, PhoneHmac, <<"/api/v1/auth/otp/send">>, {429, <<"rate_limited">>}),
                            reply_json(Req1, 429, #{
                                error => <<"rate_limited">>,
                                in_hourly_cooldown => InHourly,
                                retry_after_seconds => RetryAfter
                            }, State)
                    end;
                false ->
                    telefam_db:log_audit(<<"otp_send">>, undefined, DeviceHash, IpHmac, undefined, <<"/api/v1/auth/otp/send">>, {400, <<"denied">>}),
                    reply_json(Req1, 400, #{error => <<"invalid_phone">>}, State)
            end;
        _ ->
            reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
    end;

dispatch_verified(otp_verify, Req0, DeviceHash, _DeviceHashHex, IpHmac, _IpHmacHex, Platform, State) ->
    {ok, Body, Req1} = read_limited_body(Req0),
    case decode_json(Body) of
        {ok, #{<<"phone_e164">> := Phone, <<"otp">> := Otp}} when is_binary(Phone), is_binary(Otp) ->
            case {validate_e164(Phone), validate_otp(Otp)} of
                {true, true} ->
                    Pepper = telefam_crypto:pepper(),
                    PhoneHmac = telefam_crypto:hmac_sha256_bin(Pepper, Phone),
                    SubmittedHash = telefam_crypto:hmac_sha256_bin(Pepper, <<Phone/binary, ":", Otp/binary>>),
                    case telefam_db:verify_otp_challenge(PhoneHmac, DeviceHash, SubmittedHash) of
                        ok ->
                            {UserId, Role, _, WasRecovered} = telefam_db:upsert_user_by_phone(PhoneHmac, Phone, Platform),
                            {ok, Access, Refresh, ExpiresIn} = telefam_db:create_device_bound_session(UserId, Role, DeviceHash, Platform),
                            Profile = case telefam_db:get_user_profile(UserId, Role) of
                                {ok, P} -> P;
                                _ -> #{user_id => id_to_binary(UserId), role => Role}
                            end,
                            case WasRecovered of
                                true -> telefam_db:log_audit(<<"account_recovered">>, UserId, DeviceHash, IpHmac, PhoneHmac, <<"/api/v1/auth/otp/verify">>, {200, <<"success">>});
                                false -> ok
                            end,
                            telefam_db:log_audit(<<"otp_verify">>, UserId, DeviceHash, IpHmac, PhoneHmac, <<"/api/v1/auth/otp/verify">>, {200, <<"success">>}),
                            reply_json(Req1, 200, maps:merge(Profile, #{
                                access_token => Access,
                                refresh_token => Refresh,
                                expires_in => ExpiresIn,
                                account_recovered => WasRecovered
                            }), State);
                        {error, _Reason} ->
                            telefam_db:log_audit(<<"otp_verify">>, undefined, DeviceHash, IpHmac, PhoneHmac, <<"/api/v1/auth/otp/verify">>, {401, <<"denied">>}),
                            reply_json(Req1, 401, #{error => <<"verification_failed">>}, State)
                    end;
                _ ->
                    reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
    end;

dispatch_verified(google_verify, Req0, DeviceHash, _DeviceHashHex, IpHmac, _IpHmacHex, Platform, State) ->
    handle_oidc_verify(google, <<"/api/v1/auth/google/verify">>, Req0, DeviceHash, IpHmac, Platform, State);

dispatch_verified(apple_verify, Req0, DeviceHash, _DeviceHashHex, IpHmac, _IpHmacHex, Platform, State) ->
    handle_oidc_verify(apple, <<"/api/v1/auth/apple/verify">>, Req0, DeviceHash, IpHmac, Platform, State);

dispatch_verified(refresh, Req0, DeviceHash, _DeviceHashHex, IpHmac, _IpHmacHex, _Platform, State) ->
    {ok, Body, Req1} = read_limited_body(Req0),
    case decode_json(Body) of
        {ok, #{<<"refresh_token">> := RefreshToken}} when is_binary(RefreshToken) ->
            case telefam_db:rotate_refresh_session(RefreshToken, DeviceHash) of
                {ok, Access, NewRefresh, ExpiresIn, UserId, Role} ->
                    Profile = case telefam_db:get_user_profile(UserId, Role) of
                        {ok, P} -> P;
                        _ -> #{user_id => id_to_binary(UserId), role => Role}
                    end,
                    telefam_db:log_audit(<<"session_refresh">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/auth/session/refresh">>, {200, <<"success">>}),
                    reply_json(Req1, 200, maps:merge(Profile, #{
                        access_token => Access,
                        refresh_token => NewRefresh,
                        expires_in => ExpiresIn
                    }), State);
                {error, _} ->
                    telefam_db:log_audit(<<"session_refresh">>, undefined, DeviceHash, IpHmac, undefined, <<"/api/v1/auth/session/refresh">>, {401, <<"denied">>}),
                    reply_json(Req1, 401, #{error => <<"unauthorized">>}, State)
            end;
        _ ->
            reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
    end;

dispatch_verified(logout, Req0, DeviceHash, _DeviceHashHex, IpHmac, _IpHmacHex, _Platform, State) ->
    case extract_bearer(Req0) of
        {ok, Token} ->
            case telefam_db:validate_device_bound_session(Token, DeviceHash) of
                {ok, #{user_id := UserId}} ->
                    ok = telefam_db:revoke_session_by_access_token(Token, DeviceHash),
                    telefam_db:log_audit(<<"logout">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/auth/logout">>, {200, <<"success">>}),
                    reply_json(Req0, 200, #{status => <<"logged_out">>}, State);
                {error, _} ->
                    reply_json(Req0, 401, #{error => <<"unauthorized">>}, State)
            end;
        error ->
            reply_json(Req0, 401, #{error => <<"unauthorized">>}, State)
    end;

dispatch_verified(me, Req0, DeviceHash, _DeviceHashHex, IpHmac, _IpHmacHex, _Platform, State) ->
    case extract_bearer(Req0) of
        {ok, Token} ->
            case telefam_db:validate_device_bound_session(Token, DeviceHash) of
                {ok, #{user_id := UserId, role := Role}} ->
                    case lists:member(Role, [<<"member">>, <<"moderator">>, <<"admin">>]) of
                        true ->
                            Profile = case telefam_db:get_user_profile(UserId, Role) of
                                {ok, P} -> P;
                                _ -> #{user_id => id_to_binary(UserId), role => Role}
                            end,
                            telefam_db:log_audit(<<"profile_read">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/auth/me">>, {200, <<"success">>}),
                            reply_json(Req0, 200, Profile, State);
                        false ->
                            reply_json(Req0, 403, #{error => <<"forbidden">>}, State)
                    end;
                {error, _} ->
                    telefam_db:log_audit(<<"profile_read">>, undefined, DeviceHash, IpHmac, undefined, <<"/api/v1/auth/me">>, {401, <<"denied">>}),
                    reply_json(Req0, 401, #{error => <<"unauthorized">>}, State)
            end;
        error ->
            reply_json(Req0, 401, #{error => <<"unauthorized">>}, State)
    end.

handle_oidc_verify(Provider, Endpoint, Req0, DeviceHash, IpHmac, Platform, State) ->
    {ok, Body, Req1} = read_limited_body(Req0),
    case decode_json(Body) of
        {ok, Map} ->
            IdToken = maps:get(<<"id_token">>, Map, <<>>),
            Nonce = maps:get(<<"nonce">>, Map, <<>>),
            Verifier = case Provider of
                google -> fun telefam_google_verify:verify_google_id_token/2;
                apple -> fun telefam_google_verify:verify_apple_id_token/2
            end,
            case Verifier(IdToken, Nonce) of
                {ok, #{sub := Sub, email := Email, name := Name}} ->
                    Pepper = telefam_crypto:pepper(),
                    SubHmac = telefam_crypto:hmac_sha256_bin(Pepper, Sub),
                    EmailHmac = telefam_crypto:hmac_sha256_bin(Pepper, Email),
                    case telefam_db:upsert_user_by_provider(Provider, SubHmac, EmailHmac, Email, Name) of
                        {UserId, Role, WasRecovered} ->
                            complete_oidc_login(Provider, Endpoint, Req1, DeviceHash, IpHmac, Platform, State,
                                UserId, Role, WasRecovered);
                        {error, _} ->
                            logger:warning("oidc_persistence_failed provider=~p category=database_transaction_failed", [Provider]),
                            reply_json(Req1, 503, #{error => <<"service_unavailable">>}, State);
                        _ ->
                            logger:warning("oidc_persistence_failed provider=~p category=unexpected_result", [Provider]),
                            reply_json(Req1, 503, #{error => <<"service_unavailable">>}, State)
                    end;
                {error, Reason} ->
                    log_google_verification_failure(Provider, Reason),
                    telefam_db:log_audit(<<"oidc_verify">>, undefined, DeviceHash, IpHmac, undefined, Endpoint, {401, <<"denied">>}),
                    reply_json(Req1, 401, #{error => <<"verification_failed">>}, State)
            end;
        _ ->
            reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
    end.

complete_oidc_login(Provider, Endpoint, Req, DeviceHash, IpHmac, Platform, State, UserId, Role, WasRecovered) ->
    case telefam_db:create_device_bound_session(UserId, Role, DeviceHash, Platform) of
        {ok, Access, Refresh, ExpiresIn} ->
            Profile = case telefam_db:get_user_profile(UserId, Role) of
                {ok, P} -> P;
                _ -> #{user_id => id_to_binary(UserId), role => Role}
            end,
            case WasRecovered of
                true -> telefam_db:log_audit(<<"account_recovered">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {200, <<"success">>});
                false -> ok
            end,
            telefam_db:log_audit(<<"oidc_verify">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {200, <<"success">>}),
            reply_json(Req, 200, maps:merge(Profile, #{
                access_token => Access,
                refresh_token => Refresh,
                expires_in => ExpiresIn,
                account_recovered => WasRecovered
            }), State);
        {error, _} ->
            logger:warning("oidc_persistence_failed provider=~p category=session_creation_failed", [Provider]),
            reply_json(Req, 503, #{error => <<"service_unavailable">>}, State);
        _ ->
            logger:warning("oidc_persistence_failed provider=~p category=unexpected_session_result", [Provider]),
            reply_json(Req, 503, #{error => <<"service_unavailable">>}, State)
    end.

log_google_verification_failure(google, Reason) ->
    SafeCategory = case Reason of
        malformed_id_token -> malformed_id_token;
        invalid_signature -> invalid_signature;
        jwks_unavailable -> jwks_unavailable;
        unknown_signing_key -> unknown_signing_key;
        invalid_issuer -> invalid_issuer;
        invalid_audience -> invalid_audience;
        expired_token -> expired_token;
        missing_subject -> missing_subject;
        invalid_nonce -> invalid_nonce;
        _ -> other
    end,
    logger:warning("google_id_token_verification_failed category=~p", [SafeCategory]);
log_google_verification_failure(_, _) ->
    ok.

read_limited_body(Req0) ->
    cowboy_req:read_body(Req0, #{length => 16384}).

decode_json(Bin) ->
    try
        {ok, jsx:decode(Bin, [return_maps])}
    catch
        _:_ -> error
    end.

extract_bearer(Req) ->
    case cowboy_req:header(<<"authorization">>, Req, <<>>) of
        <<"Bearer ", Token/binary>> when byte_size(Token) >= 16 -> {ok, Token};
        _ -> error
    end.

validate_e164(Phone) ->
    case re:run(Phone, "^\\+[1-9][0-9]{6,14}$", [{capture, none}]) of
        match -> true;
        nomatch -> false
    end.

validate_otp(Otp) ->
    case re:run(Otp, "^[0-9]{6}$", [{capture, none}]) of
        match -> true;
        nomatch -> false
    end.

validate_platform(<<"android">>) -> <<"android">>;
validate_platform(<<"ios">>) -> <<"ios">>;
validate_platform(<<"ipados">>) -> <<"ipados">>;
validate_platform(<<"watchos">>) -> <<"watchos">>;
validate_platform(_) -> <<"android">>.

format_ip({{A, B, C, D}, _Port}) ->
    list_to_binary(io_lib:format("~B.~B.~B.~B", [A, B, C, D]));
format_ip({Addr, _Port}) ->
    list_to_binary(inet:ntoa(Addr)).

id_to_binary(Value) when is_binary(Value) -> Value;
id_to_binary(Value) when is_list(Value) -> list_to_binary(Value);
id_to_binary(_) -> <<>>.

reply_json(Req0, Status, Map, State) ->
    Headers = #{
        <<"content-type">> => <<"application/json; charset=utf-8">>,
        <<"cache-control">> => <<"no-store">>,
        <<"x-content-type-options">> => <<"nosniff">>,
        <<"strict-transport-security">> => <<"max-age=31536000; includeSubDomains">>
    },
    Req1 = cowboy_req:reply(Status, Headers, jsx:encode(Map), Req0),
    {ok, Req1, State}.
