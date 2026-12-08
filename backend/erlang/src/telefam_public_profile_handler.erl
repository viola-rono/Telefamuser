-module(telefam_public_profile_handler).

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
                    telefam_db:log_audit(<<"public_profile_auth_denied">>, undefined, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {401, <<"denied">>}),
                    reply_json(Req0, 401, #{error => <<"unauthorized">>}, State)
            end
    end.

dispatch(public_profile, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case cowboy_req:method(Req0) of
        <<"GET">> ->
            TargetLookup = sanitize_lookup(cowboy_req:binding(target, Req0, <<>>)),
            case TargetLookup of
                <<>> ->
                    reply_json(Req0, 400, #{error => <<"invalid_target">>}, State);
                _ ->
                    case telefam_db:get_public_profile(UserId, Role, TargetLookup) of
                        {ok, Profile} ->
                            telefam_db:log_audit(<<"public_profile_view">>, UserId, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {200, <<"success">>}),
                            reply_json(Req0, 200, #{profile => Profile}, State);
                        {error, not_found} ->
                            reply_json(Req0, 404, #{error => <<"not_found">>}, State)
                    end
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(profile_connections, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case cowboy_req:method(Req0) of
        <<"GET">> ->
            TargetId = cowboy_req:binding(target, Req0, <<>>),
            Qs = cowboy_req:parse_qs(Req0),
            Kind = sanitize_connection_kind(proplists:get_value(<<"kind">>, Qs, <<"followers">>)),
            Limit = clamp_int(proplists:get_value(<<"limit">>, Qs, <<"60">>), 1, 120, 60),
            Offset = clamp_int(proplists:get_value(<<"offset">>, Qs, <<"0">>), 0, 5000, 0),
            case is_uuid(TargetId) of
                false ->
                    reply_json(Req0, 400, #{error => <<"invalid_target">>}, State);
                true ->
                    case Kind of
                        <<"subscribers">> ->
                            %% First verify privacy permission via DB before returning subscribers list
                            case telefam_db:list_profile_connections(UserId, Role, TargetId, <<"subscribers">>, Limit, Offset) of
                                {error, privacy_restricted} ->
                                    telefam_db:log_audit(<<"connections_privacy_denied">>, UserId, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {403, <<"denied">>}),
                                    reply_json(Req0, 403, #{error => <<"privacy_restricted">>}, State);
                                {ok, Users} ->
                                    reply_json(Req0, 200, #{users => Users, kind => Kind}, State)
                            end;
                        _ ->
                            case telefam_db:list_profile_connections(UserId, Role, TargetId, Kind, Limit, Offset) of
                                {error, privacy_restricted} ->
                                    telefam_db:log_audit(<<"connections_privacy_denied">>, UserId, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {403, <<"denied">>}),
                                    reply_json(Req0, 403, #{error => <<"privacy_restricted">>}, State);
                                {ok, Users} ->
                                    telefam_db:log_audit(<<"connections_list">>, UserId, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {200, <<"success">>}),
                                    reply_json(Req0, 200, #{users => Users, kind => Kind}, State)
                            end
                    end
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(set_nickname, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case cowboy_req:method(Req0) of
        <<"PUT">> ->
            {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 8192}),
            case decode_json(Body) of
                {ok, #{<<"target_user_id">> := TargetId, <<"nickname">> := RawNick}} when is_binary(TargetId), is_binary(RawNick) ->
                    case is_uuid(TargetId) of
                        false ->
                            reply_json(Req1, 400, #{error => <<"invalid_target">>}, State);
                        true ->
                            CleanNick = sanitize_text(RawNick, 40),
                            case telefam_db:set_user_nickname(UserId, Role, TargetId, CleanNick) of
                                {ok, SavedNick} ->
                                    telefam_db:log_audit(<<"nickname_update">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/profile/nickname">>, {200, <<"success">>}),
                                    reply_json(Req1, 200, #{target_user_id => TargetId, custom_nickname => SavedNick}, State);
                                {error, cannot_nickname_self} ->
                                    reply_json(Req1, 400, #{error => <<"cannot_nickname_self">>}, State);
                                {error, _} ->
                                    reply_json(Req1, 400, #{error => <<"nickname_failed">>}, State)
                            end
                    end;
                _ ->
                    reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(block_user, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case cowboy_req:method(Req0) of
        <<"POST">> ->
            {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 4096}),
            case decode_json(Body) of
                {ok, #{<<"target_user_id">> := TargetId}} when is_binary(TargetId) ->
                    case is_uuid(TargetId) of
                        false ->
                            reply_json(Req1, 400, #{error => <<"invalid_target">>}, State);
                        true ->
                            case telefam_db:set_user_block(UserId, Role, TargetId, true) of
                                ok ->
                                    telefam_db:log_audit(<<"user_block">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/profile/block">>, {200, <<"success">>}),
                                    reply_json(Req1, 200, #{blocked => true, target_user_id => TargetId}, State);
                                {error, cannot_block_self} ->
                                    reply_json(Req1, 400, #{error => <<"cannot_block_self">>}, State)
                            end
                    end;
                _ ->
                    reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(unblock_user, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case cowboy_req:method(Req0) of
        <<"DELETE">> ->
            TargetId = cowboy_req:binding(target_id, Req0, <<>>),
            case is_uuid(TargetId) of
                false ->
                    reply_json(Req0, 400, #{error => <<"invalid_target">>}, State);
                true ->
                    ok = telefam_db:set_user_block(UserId, Role, TargetId, false),
                    telefam_db:log_audit(<<"user_unblock">>, UserId, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {200, <<"success">>}),
                    reply_json(Req0, 200, #{blocked => false, target_user_id => TargetId}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(list_blocked, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case cowboy_req:method(Req0) of
        <<"GET">> ->
            {ok, Blocked} = telefam_db:list_blocked_users(UserId, Role),
            telefam_db:log_audit(<<"blocked_list_view">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/profile/blocked">>, {200, <<"success">>}),
            reply_json(Req0, 200, #{blocked_users => Blocked}, State);
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(report_user, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case cowboy_req:method(Req0) of
        <<"POST">> ->
            {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 8192}),
            case decode_json(Body) of
                {ok, #{<<"target_user_id">> := TargetId, <<"category">> := Category} = Map} when is_binary(TargetId), is_binary(Category) ->
                    Details = maps:get(<<"details">>, Map, <<>>),
                    CleanCategory = sanitize_report_category(Category),
                    CleanDetails = sanitize_text(Details, 400),
                    case {is_uuid(TargetId), CleanCategory} of
                        {true, valid_err} ->
                            reply_json(Req1, 400, #{error => <<"invalid_report_category">>}, State);
                        {false, _} ->
                            reply_json(Req1, 400, #{error => <<"invalid_target">>}, State);
                        {true, ValidCat} ->
                            case telefam_db:submit_user_report(UserId, Role, TargetId, ValidCat, CleanDetails) of
                                {ok, ReportId} ->
                                    telefam_db:log_audit(<<"user_report_submit">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/profile/report">>, {200, <<"success">>}),
                                    reply_json(Req1, 200, #{report_id => ReportId, status => <<"submitted">>}, State);
                                {error, cannot_report_self} ->
                                    reply_json(Req1, 400, #{error => <<"cannot_report_self">>}, State)
                            end
                    end;
                _ ->
                    reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(update_privacy, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case cowboy_req:method(Req0) of
        <<"PUT">> ->
            {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 4096}),
            case decode_json(Body) of
                {ok, #{
                    <<"privacy_show_followers">> := ShowFollowers,
                    <<"privacy_show_following">> := ShowFollowing,
                    <<"privacy_show_subscribers">> := ShowSubscribers
                }} when is_boolean(ShowFollowers), is_boolean(ShowFollowing), is_boolean(ShowSubscribers) ->
                    case telefam_db:update_privacy_settings(UserId, Role, ShowFollowers, ShowFollowing, ShowSubscribers) of
                        {ok, Profile} ->
                            telefam_db:log_audit(<<"privacy_settings_update">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/profile/privacy">>, {200, <<"success">>}),
                            reply_json(Req1, 200, #{profile => Profile}, State);
                        {error, _} ->
                            reply_json(Req1, 400, #{error => <<"privacy_update_failed">>}, State)
                    end;
                _ ->
                    reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end.

sanitize_lookup(Bin) when is_binary(Bin) ->
    Clean0 = re:replace(Bin, "[^a-zA-Z0-9_@-]", "", [global, {return, binary}]),
    Clean1 = string:trim(Clean0),
    case byte_size(Clean1) > 64 of
        true -> <<>>;
        false -> Clean1
    end;
sanitize_lookup(_) -> <<>>.

sanitize_connection_kind(<<"followers">>) -> <<"followers">>;
sanitize_connection_kind(<<"following">>) -> <<"following">>;
sanitize_connection_kind(<<"subscribers">>) -> <<"subscribers">>;
sanitize_connection_kind(_) -> <<"followers">>.

sanitize_report_category(Cat) when is_binary(Cat) ->
    case string:lowercase(string:trim(Cat)) of
        <<"spam">> -> <<"spam">>;
        <<"harassment">> -> <<"harassment">>;
        <<"impersonation">> -> <<"impersonation">>;
        <<"inappropriate">> -> <<"inappropriate">>;
        <<"scam">> -> <<"scam">>;
        <<"other">> -> <<"other">>;
        _ -> valid_err
    end;
sanitize_report_category(_) -> valid_err.

sanitize_text(Bin, MaxLen) when is_binary(Bin) ->
    Clean0 = re:replace(Bin, "[<>\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]", "", [global, {return, binary}]),
    Trimmed = string:trim(Clean0),
    case byte_size(Trimmed) > MaxLen of
        true -> binary:part(Trimmed, 0, MaxLen);
        false -> Trimmed
    end;
sanitize_text(_, _) -> <<>>.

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
