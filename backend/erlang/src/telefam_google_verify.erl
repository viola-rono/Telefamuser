-module(telefam_google_verify).

-export([init_ets/0, verify_google_id_token/2, verify_apple_id_token/2]).

-define(JWKS_TABLE, telefam_jwks_cache).
-define(GOOGLE_JWKS_URL, "https://www.googleapis.com/oauth2/v3/certs").
-define(APPLE_JWKS_URL, "https://appleid.apple.com/auth/keys").

init_ets() ->
    case ets:info(?JWKS_TABLE) of
        undefined ->
            ets:new(?JWKS_TABLE, [named_table, public, set, {read_concurrency, true}]);
        _ ->
            ok
    end.

verify_google_id_token(IdToken, ExpectedNonce) ->
    Aud = env_bin("GOOGLE_WEB_CLIENT_ID", ""),
    verify_oidc_jwt(google, ?GOOGLE_JWKS_URL, IdToken, [<<"https://accounts.google.com">>, <<"accounts.google.com">>], Aud, ExpectedNonce).

verify_apple_id_token(IdToken, ExpectedNonce) ->
    Aud = env_bin("APPLE_BUNDLE_ID", "com.developersforrum.company.app"),
    verify_oidc_jwt(apple, ?APPLE_JWKS_URL, IdToken, [<<"https://appleid.apple.com">>], Aud, ExpectedNonce).

env_bin(Key, Default) ->
    case os:getenv(Key) of
        false -> list_to_binary(Default);
        "" -> list_to_binary(Default);
        Val -> list_to_binary(Val)
    end.

verify_oidc_jwt(Provider, JwksUrl, TokenBin, AllowedIssuers, ExpectedAud, ExpectedNonce) ->
    try
        {_HeaderModules, HeaderFields} = jose_jws:to_map(jose_jwt:peek_protected(TokenBin)),
        #{<<"kid">> := Kid} = HeaderFields,
        Keys = fetch_jwks(Provider, JwksUrl),
        case Keys of
            [] ->
                {error, jwks_unavailable};
            _ ->
                case find_key(Keys, Kid) of
                    {ok, Jwk} ->
                        case jose_jwt:verify_strict(Jwk, [<<"RS256">>], TokenBin) of
                            {true, {jose_jwt, Claims}, _Jws} ->
                                validate_claims(Claims, AllowedIssuers, ExpectedAud, ExpectedNonce);
                            _ ->
                                {error, invalid_signature}
                        end;
                    error ->
                        {error, unknown_signing_key}
                end
        end
    catch
        _:_ -> {error, malformed_id_token}
    end.

validate_claims(Claims, AllowedIssuers, ExpectedAud, ExpectedNonce) ->
    Now = erlang:system_time(second),
    Iss = maps:get(<<"iss">>, Claims, <<>>),
    Aud = maps:get(<<"aud">>, Claims, <<>>),
    Exp = maps:get(<<"exp">>, Claims, 0),
    Sub = maps:get(<<"sub">>, Claims, <<>>),
    Nonce = maps:get(<<"nonce">>, Claims, <<>>),
    Email = maps:get(<<"email">>, Claims, <<>>),
    Name = maps:get(<<"name">>, Claims, <<"Developer">>),
    NonceOk = case ExpectedNonce of
        <<>> -> true;
        _ -> telefam_crypto:constant_time_equals(Nonce, ExpectedNonce) orelse
             telefam_crypto:constant_time_equals(Nonce, telefam_crypto:sha256_hex(ExpectedNonce))
    end,
    IssuerOk = lists:member(Iss, AllowedIssuers),
    AudienceOk = Aud =:= ExpectedAud orelse ExpectedAud =:= <<>>,
    ExpiryOk = Exp > Now,
    SubjectOk = byte_size(Sub) > 0,
    case {IssuerOk, AudienceOk, ExpiryOk, SubjectOk, NonceOk} of
        {true, true, true, true, true} ->
            {ok, #{sub => Sub, email => Email, name => Name}};
        {false, _, _, _, _} -> {error, invalid_issuer};
        {_, false, _, _, _} -> {error, invalid_audience};
        {_, _, false, _, _} -> {error, expired_token};
        {_, _, _, false, _} -> {error, missing_subject};
        {_, _, _, _, false} -> {error, invalid_nonce}
    end.

fetch_jwks(Provider, Url) ->
    Now = erlang:system_time(second),
    case ets:lookup(?JWKS_TABLE, Provider) of
        [{Provider, Keys, ExpiresAt}] when ExpiresAt > Now ->
            Keys;
        _ ->
            TlsOptions = [
                {verify, verify_peer},
                {cacerts, public_key:cacerts_get()},
                {server_name_indication, jwks_server_name(Provider)},
                {customize_hostname_check, [{match_fun, public_key:pkix_verify_hostname_match_fun(https)}]}
            ],
            case httpc:request(get, {Url, []}, [{ssl, TlsOptions}, {timeout, 4000}], []) of
                {ok, {{_, 200, _}, _Headers, Body}} ->
                    #{<<"keys">> := Keys} = jsx:decode(list_to_binary(Body), [return_maps]),
                    ets:insert(?JWKS_TABLE, {Provider, Keys, Now + 3600}),
                    Keys;
                _ ->
                    []
            end
    end.

jwks_server_name(google) -> "www.googleapis.com";
jwks_server_name(apple) -> "appleid.apple.com".

find_key([], _Kid) -> error;
find_key([Key | Rest], Kid) ->
    case maps:get(<<"kid">>, Key, undefined) =:= Kid of
        true -> {ok, jose_jwk:from_map(Key)};
        false -> find_key(Rest, Kid)
    end.
