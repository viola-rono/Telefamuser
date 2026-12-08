-module(telefam_community_handler).

-export([init/2]).

init(Req0, #{action := Action} = State) ->
    PeerIp = format_ip(cowboy_req:peer(Req0)),
    IpHmac = telefam_crypto:hmac_sha256_bin(telefam_crypto:pepper(), PeerIp),
    IpHmacHex = telefam_crypto:hmac_sha256_hex(telefam_crypto:pepper(), PeerIp),
    case telefam_rate_limiter:check_burst(IpHmacHex) of
        {error, burst_limited} ->
            reply_json(Req0, 429, #{error => <<"rate_limit_or_risk_blocked">>}, State);
        ok ->
            verify_device_and_auth(Action, Req0, IpHmac, State)
    end.

verify_device_and_auth(Action, Req0, IpHmac, State) ->
    DeviceId = cowboy_req:header(<<"x-device-id">>, Req0, <<>>),
    TsHeader = cowboy_req:header(<<"x-telefam-timestamp">>, Req0, <<>>),
    NonceHeader = cowboy_req:header(<<"x-telefam-nonce">>, Req0, <<>>),
    case {byte_size(DeviceId) >= 12, telefam_crypto:verify_and_record_nonce(TsHeader, NonceHeader), extract_bearer(Req0)} of
        {false, _, _} ->
            reply_json(Req0, 400, #{error => <<"invalid_device_binding">>}, State);
        {true, {error, _}, _} ->
            reply_json(Req0, 401, #{error => <<"invalid_request_window">>}, State);
        {true, ok, error} ->
            reply_json(Req0, 401, #{error => <<"unauthorized">>}, State);
        {true, ok, {ok, Token}} ->
            DeviceHash = telefam_crypto:sha256_bin(DeviceId),
            case telefam_db:validate_device_bound_session(Token, DeviceHash) of
                {ok, #{user_id := UserId, role := Role}} ->
                    case lists:member(Role, [<<"member">>, <<"moderator">>, <<"admin">>]) of
                        true ->
                            dispatch(Action, Req0, UserId, Role, DeviceHash, IpHmac, State);
                        false ->
                            reply_json(Req0, 403, #{error => <<"forbidden">>}, State)
                    end;
                {error, _} ->
                    telefam_db:log_audit(<<"community_auth_denied">>, undefined, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {401, <<"denied">>}),
                    reply_json(Req0, 401, #{error => <<"unauthorized">>}, State)
            end
    end.

dispatch(community_list, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case cowboy_req:method(Req0) of
        <<"GET">> ->
            Qs = cowboy_req:parse_qs(Req0),
            Tab = sanitize_tab(proplists:get_value(<<"tab">>, Qs, <<"all">>)),
            Query = sanitize_query(proplists:get_value(<<"q">>, Qs, <<>>)),
            Sort = sanitize_sort(proplists:get_value(<<"sort">>, Qs, <<"default">>)),
            Limit = clamp_int(proplists:get_value(<<"limit">>, Qs, <<"60">>), 1, 120, 60),
            Offset = clamp_int(proplists:get_value(<<"offset">>, Qs, <<"0">>), 0, 5000, 0),
            case Tab of
                T when T =:= <<"groups">>; T =:= <<"channels">> ->
                    telefam_db:log_audit(<<"community_list">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/community/users">>, {200, <<"coming_soon">>}),
                    reply_json(Req0, 200, #{users => [], tab => T, coming_soon => true}, State);
                _ ->
                    {ok, Users} = telefam_db:list_community_members(UserId, Role, Tab, Query, Sort, Limit, Offset),
                    telefam_db:log_audit(<<"community_list">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/community/users">>, {200, <<"success">>}),
                    reply_json(Req0, 200, #{users => Users, tab => Tab, sort => Sort}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(community_follow, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case cowboy_req:method(Req0) of
        <<"POST">> ->
            {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 8192}),
            case decode_json(Body) of
                {ok, #{<<"target_user_id">> := TargetId, <<"action">> := Action}} when is_binary(TargetId), is_binary(Action) ->
                    case {is_uuid(TargetId), lists:member(Action, [<<"follow">>, <<"unfollow">>])} of
                        {true, true} ->
                            case telefam_db:toggle_follow_with_risk(UserId, Role, TargetId, Action, DeviceHash, IpHmac) of
                                {ok, Res} ->
                                    telefam_db:log_audit(<<"community_", Action/binary>>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/community/follow">>, {200, <<"success">>}),
                                    reply_json(Req1, 200, Res, State);
                                {error, {risk_blocked, _RiskScore, RetryAfter}} ->
                                    telefam_db:log_audit(<<"community_follow_risk_blocked">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/community/follow">>, {429, <<"risk_blocked">>}),
                                    reply_json(Req1, 429, #{
                                        error => <<"rate_limit_or_risk_blocked">>,
                                        retry_after_seconds => RetryAfter
                                    }, State);
                                {error, cannot_follow_self} ->
                                    reply_json(Req1, 400, #{error => <<"cannot_follow_self">>}, State);
                                {error, target_not_found} ->
                                    reply_json(Req1, 404, #{error => <<"target_not_found">>}, State);
                                {error, _} ->
                                    reply_json(Req1, 400, #{error => <<"follow_failed">>}, State)
                            end;
                        _ ->
                            reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
                    end;
                _ ->
                    reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end.

sanitize_tab(<<"all">>) -> <<"all">>;
sanitize_tab(<<"followers">>) -> <<"followers">>;
sanitize_tab(<<"following">>) -> <<"following">>;
sanitize_tab(<<"groups">>) -> <<"groups">>;
sanitize_tab(<<"channels">>) -> <<"channels">>;
sanitize_tab(_) -> <<"all">>.

sanitize_sort(<<"suggested">>) -> <<"suggested">>;
sanitize_sort(<<"followers">>) -> <<"followers">>;
sanitize_sort(<<"newest">>) -> <<"newest">>;
sanitize_sort(_) -> <<"default">>.

sanitize_query(Bin) when is_binary(Bin) ->
    Clean0 = re:replace(Bin, "[^a-zA-Z0-9_ @.-]", "", [global, {return, binary}]),
    Clean1 = binary:replace(Clean0, <<"%">>, <<>>, [global]),
    Clean2 = binary:replace(Clean1, <<"@">>, <<>>, [global]),
    Trimmed = string:trim(Clean2),
    case byte_size(Trimmed) > 48 of
        true -> binary:part(Trimmed, 0, 48);
        false -> Trimmed
    end;
sanitize_query(_) -> <<>>.

clamp_int(Bin, Min, Max, Default) ->
    case catch binary_to_integer(Bin) of
        N when is_integer(N), N >= Min, N =< Max -> N;
        N when is_integer(N), N < Min -> Min;
        N when is_integer(N), N > Max -> Max;
        _ -> Default
    end.

is_uuid(Id) when is_binary(Id) ->
    case re:run(Id, "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$", [{capture, none}]) of
        match -> true;
        nomatch -> false
    end;
is_uuid(_) -> false.

extract_bearer(Req) ->
    case cowboy_req:header(<<"authorization">>, Req, <<>>) of
        <<"Bearer ", Token/binary>> when byte_size(Token) >= 16 -> {ok, Token};
        _ -> error
    end.

format_ip({{A, B, C, D}, _Port}) ->
    list_to_binary(io_lib:format("~B.~B.~B.~B", [A, B, C, D]));
format_ip({Addr, _Port}) ->
    list_to_binary(inet:ntoa(Addr)).

decode_json(Bin) ->
    try {ok, jsx:decode(Bin, [return_maps])} catch _:_ -> error end.

reply_json(Req0, Status, Map, State) ->
    Headers = #{
        <<"content-type">> => <<"application/json; charset=utf-8">>,
        <<"cache-control">> => <<"no-store">>,
        <<"x-content-type-options">> => <<"nosniff">>,
        <<"strict-transport-security">> => <<"max-age=31536000; includeSubDomains">>
    },
    Req1 = cowboy_req:reply(Status, Headers, jsx:encode(Map), Req0),
    {ok, Req1, State}.
