-module(telefam_profile_handler).

-export([init/2]).

-define(MAX_MEDIA_BODY, 10485760). %% 10 MB

init(Req0, #{action := Action} = State) ->
    PeerIp = format_ip(cowboy_req:peer(Req0)),
    IpHmac = telefam_crypto:hmac_sha256_bin(telefam_crypto:pepper(), PeerIp),
    IpHmacHex = telefam_crypto:hmac_sha256_hex(telefam_crypto:pepper(), PeerIp),
    case telefam_rate_limiter:check_burst(IpHmacHex) of
        {error, burst_limited} ->
            reply_json(Req0, 429, #{error => <<"rate_limited">>}, State);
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
                    telefam_db:log_audit(<<"profile_auth_denied">>, undefined, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {401, <<"denied">>}),
                    reply_json(Req0, 401, #{error => <<"unauthorized">>}, State)
            end
    end.

dispatch(profile_get_or_put, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case cowboy_req:method(Req0) of
        <<"GET">> ->
            dispatch(profile_get, Req0, UserId, Role, DeviceHash, IpHmac, State);
        <<"PUT">> ->
            dispatch(profile_update, Req0, UserId, Role, DeviceHash, IpHmac, State);
        <<"PATCH">> ->
            dispatch(profile_update, Req0, UserId, Role, DeviceHash, IpHmac, State);
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(profile_get, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    case telefam_db:get_user_profile(UserId, Role) of
        {ok, Profile} ->
            telefam_db:log_audit(<<"profile_get">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/profile/me">>, {200, <<"success">>}),
            reply_json(Req0, 200, Profile, State);
        _ ->
            reply_json(Req0, 404, #{error => <<"not_found">>}, State)
    end;

dispatch(profile_update, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 32768}),
    case decode_json(Body) of
        {ok, Map} ->
            case validate_and_sanitize_profile_map(Map) of
                {ok, CleanProfile} ->
                    case telefam_db:update_user_profile(UserId, Role, CleanProfile) of
                        {ok, Updated} ->
                            telefam_db:log_audit(<<"profile_update">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/profile/me">>, {200, <<"success">>}),
                            reply_json(Req1, 200, Updated, State);
                        {error, username_taken} ->
                            telefam_db:log_audit(<<"profile_update_conflict">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/profile/me">>, {409, <<"denied">>}),
                            reply_json(Req1, 409, #{error => <<"username_taken">>}, State);
                        {error, _} ->
                            reply_json(Req1, 400, #{error => <<"update_failed">>}, State)
                    end;
                {error, FieldErr} ->
                    telefam_db:log_audit(<<"profile_update_invalid">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/profile/me">>, {400, <<"denied">>}),
                    reply_json(Req1, 400, #{error => FieldErr}, State)
            end;
        error ->
            reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
    end;

dispatch(phone_verify_link, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 16384}),
    case decode_json(Body) of
        {ok, #{<<"phone_e164">> := Phone, <<"otp">> := Otp}} when is_binary(Phone), is_binary(Otp) ->
            case {validate_e164(Phone), validate_otp(Otp)} of
                {true, true} ->
                    Pepper = telefam_crypto:pepper(),
                    PhoneHmac = telefam_crypto:hmac_sha256_bin(Pepper, Phone),
                    SubmittedHash = telefam_crypto:hmac_sha256_bin(Pepper, <<Phone/binary, ":", Otp/binary>>),
                    case telefam_db:verify_otp_challenge(PhoneHmac, DeviceHash, SubmittedHash) of
                        ok ->
                            case telefam_db:link_verified_phone(UserId, Role, PhoneHmac, Phone) of
                                {ok, Updated} ->
                                    telefam_db:log_audit(<<"phone_verify_link">>, UserId, DeviceHash, IpHmac, PhoneHmac, <<"/api/v1/profile/phone/verify-link">>, {200, <<"success">>}),
                                    reply_json(Req1, 200, Updated, State);
                                {error, phone_already_in_use} ->
                                    telefam_db:log_audit(<<"phone_verify_link_conflict">>, UserId, DeviceHash, IpHmac, PhoneHmac, <<"/api/v1/profile/phone/verify-link">>, {409, <<"denied">>}),
                                    reply_json(Req1, 409, #{error => <<"phone_in_use">>}, State);
                                {error, _} ->
                                    reply_json(Req1, 400, #{error => <<"update_failed">>}, State)
                            end;
                        {error, _} ->
                            telefam_db:log_audit(<<"phone_verify_link_denied">>, UserId, DeviceHash, IpHmac, PhoneHmac, <<"/api/v1/profile/phone/verify-link">>, {401, <<"denied">>}),
                            reply_json(Req1, 401, #{error => <<"verification_failed">>}, State)
                    end;
                _ ->
                    reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
    end;

dispatch(media_upload_avatar, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    handle_media_upload(<<"avatar">>, Req0, UserId, Role, DeviceHash, IpHmac, State);

dispatch(media_upload_cover, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    handle_media_upload(<<"cover">>, Req0, UserId, Role, DeviceHash, IpHmac, State);

dispatch(media_delete_cover, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    MediaId = cowboy_req:binding(media_id, Req0, <<>>),
    case is_uuid(MediaId) of
        true ->
            case telefam_db:delete_cover_media(UserId, Role, MediaId) of
                {ok, Filename} ->
                    _ = telefam_media_processor:delete_confined_media(Filename),
                    {ok, Profile} = telefam_db:get_user_profile(UserId, Role),
                    telefam_db:log_audit(<<"media_delete_cover">>, UserId, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {200, <<"success">>}),
                    reply_json(Req0, 200, Profile, State);
                {error, not_found} ->
                    reply_json(Req0, 404, #{error => <<"not_found">>}, State)
            end;
        false ->
            reply_json(Req0, 400, #{error => <<"invalid_media_id">>}, State)
    end;

dispatch(media_fetch, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    MediaId = cowboy_req:binding(media_id, Req0, <<>>),
    case is_uuid(MediaId) of
        true ->
            case telefam_db:get_media_file_for_read(UserId, Role, MediaId) of
                {ok, Filename, Mime} ->
                    case telefam_media_processor:read_confined_media(Filename) of
                        {ok, Bytes} ->
                            Headers = #{
                                <<"content-type">> => Mime,
                                <<"cache-control">> => <<"private, max-age=86400">>,
                                <<"x-content-type-options">> => <<"nosniff">>
                            },
                            Req1 = cowboy_req:reply(200, Headers, Bytes, Req0),
                            {ok, Req1, State};
                        {error, _} ->
                            reply_json(Req0, 404, #{error => <<"not_found">>}, State)
                    end;
                {error, not_found} ->
                    telefam_db:log_audit(<<"media_fetch_denied">>, UserId, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {404, <<"denied">>}),
                    reply_json(Req0, 404, #{error => <<"not_found">>}, State)
            end;
        false ->
            reply_json(Req0, 400, #{error => <<"invalid_media_id">>}, State)
    end.

handle_media_upload(Kind, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    Endpoint = cowboy_req:path(Req0),
    DeclaredExt = cowboy_req:header(<<"x-media-ext">>, Req0, <<"jpg">>),
    case read_capped_body(Req0, ?MAX_MEDIA_BODY, <<>>) of
        {ok, RawBytes, Req1} ->
            case telefam_media_processor:sanitize_and_store(RawBytes, Kind, DeclaredExt) of
                {ok, Meta} ->
                    try telefam_db:save_user_media(UserId, Role, Kind, Meta) of
                        {ok, MediaId, OldFiles} ->
                            lists:foreach(fun(F) -> _ = telefam_media_processor:delete_confined_media(F) end, OldFiles),
                            {ok, Profile} = telefam_db:get_user_profile(UserId, Role),
                            telefam_db:log_audit(<<"media_upload_ok">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {200, <<"success">>}),
                            reply_json(Req1, 200, maps:merge(Profile, #{
                                uploaded_media_id => MediaId,
                                fingerprint_sha256 => maps:get(fingerprint_sha256, Meta)
                            }), State)
                    catch
                        throw:{abort_tx, cover_limit_reached} ->
                            _ = telefam_media_processor:delete_confined_media(maps:get(storage_filename, Meta)),
                            telefam_db:log_audit(<<"media_cover_limit">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {409, <<"denied">>}),
                            reply_json(Req1, 409, #{error => <<"cover_limit_reached">>}, State)
                    end;
                {error, size_limit_exceeded} ->
                    telefam_db:log_audit(<<"media_rejected_size">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {413, <<"denied">>}),
                    reply_json(Req1, 413, #{error => <<"file_too_large">>}, State);
                {error, media_processing_timeout} ->
                    telefam_db:log_audit(<<"media_rejected_timeout">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {408, <<"error">>}),
                    reply_json(Req1, 408, #{error => <<"processing_timeout">>}, State);
                {error, _Reason} ->
                    telefam_db:log_audit(<<"media_rejected_malicious">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {422, <<"denied">>}),
                    reply_json(Req1, 422, #{error => <<"invalid_or_malicious_media">>}, State)
            end;
        {too_large, Req1} ->
            telefam_db:log_audit(<<"media_rejected_size_stream">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {413, <<"denied">>}),
            reply_json(Req1, 413, #{error => <<"file_too_large">>}, State)
    end.

read_capped_body(Req0, MaxBytes, Acc) ->
    case cowboy_req:read_body(Req0, #{length => 1048576}) of
        {ok, Chunk, Req1} ->
            Combined = <<Acc/binary, Chunk/binary>>,
            case byte_size(Combined) > MaxBytes of
                true -> {too_large, Req1};
                false -> {ok, Combined, Req1}
            end;
        {more, Chunk, Req1} ->
            Combined = <<Acc/binary, Chunk/binary>>,
            case byte_size(Combined) > MaxBytes of
                true -> {too_large, Req1};
                false -> read_capped_body(Req1, MaxBytes, Combined)
            end
    end.

validate_and_sanitize_profile_map(Map) ->
    DisplayName = sanitize_text(maps:get(<<"display_name">>, Map, <<"telefamuser">>), false, 40),
    RawUser = string:lowercase(sanitize_text(maps:get(<<"username">>, Map, <<>>), false, 32)),
    Username = case RawUser of
        <<"@", Rest/binary>> -> Rest;
        Other -> Other
    end,
    CountryIso = string:uppercase(sanitize_text(maps:get(<<"country_iso">>, Map, <<>>), false, 2)),
    Gender = validate_gender(maps:get(<<"gender">>, Map, <<"prefer_not_to_say">>)),
    Dob = sanitize_text(maps:get(<<"date_of_birth">>, Map, <<>>), false, 10),
    Bio = sanitize_text(maps:get(<<"bio">>, Map, <<>>), true, 160),
    case {re:run(Username, "^[a-z][a-z0-9_]{3,29}$", [{capture, none}]), validate_dob(Dob)} of
        {nomatch, _} -> {error, <<"invalid_username">>};
        {match, false} -> {error, <<"invalid_dob">>};
        {match, true} ->
            {ok, #{
                display_name => case DisplayName of <<>> -> <<"telefamuser">>; D -> D end,
                username => Username,
                country_iso => CountryIso,
                gender => Gender,
                date_of_birth => Dob,
                bio => Bio
            }}
    end.

sanitize_text(Bin, AllowNewlines, MaxChars) when is_binary(Bin) ->
    Clean0 = re:replace(Bin, "[<>\\x00-\\x08\\x0B-\\x1F\\x7F]", "", [global, {return, binary}]),
    Clean1 = case AllowNewlines of
        true -> Clean0;
        false -> re:replace(Clean0, "[\\r\\n]+", " ", [global, {return, binary}])
    end,
    Trimmed = string:trim(Clean1),
    case byte_size(Trimmed) > MaxChars * 4 of
        true -> binary:part(Trimmed, 0, MaxChars * 4);
        false -> Trimmed
    end;
sanitize_text(_, _, _) -> <<>>.

validate_gender(<<"male">>) -> <<"male">>;
validate_gender(<<"female">>) -> <<"female">>;
validate_gender(<<"non_binary">>) -> <<"non_binary">>;
validate_gender(<<"other">>) -> <<"other">>;
validate_gender(_) -> <<"prefer_not_to_say">>.

validate_dob(<<>>) -> true;
validate_dob(Dob) ->
    case re:run(Dob, "^(19|20)[0-9]{2}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$", [{capture, none}]) of
        match -> true;
        nomatch -> false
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
