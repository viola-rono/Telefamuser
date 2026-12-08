-module(telefam_settings_handler).

-export([init/2]).

init(Req0, #{action := Action} = State) ->
    PeerIp = format_ip(cowboy_req:peer(Req0)),
    IpHmac = telefam_crypto:hmac_sha256_bin(telefam_crypto:pepper(), PeerIp),
    IpHmacHex = telefam_crypto:hmac_sha256_hex(telefam_crypto:pepper(), PeerIp),
    case telefam_rate_limiter:check_burst(IpHmacHex) of
        {error, burst_limited} ->
            reply_json(Req0, 429, #{error => <<"rate_limited">>}, State);
        ok ->
            verify_device_and_auth(Action, Req0, IpHmac, IpHmacHex, State)
    end.

verify_device_and_auth(Action, Req0, IpHmac, IpHmacHex, State) ->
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
            DeviceHashHex = telefam_crypto:sha256_hex(DeviceId),
            case telefam_db:validate_device_bound_session(Token, DeviceHash) of
                {ok, #{user_id := UserId, role := Role}} ->
                    case lists:member(Role, [<<"member">>, <<"moderator">>, <<"admin">>]) of
                        true ->
                            dispatch(Action, Req0, UserId, Role, DeviceHash, DeviceHashHex, IpHmac, IpHmacHex, State);
                        false ->
                            reply_json(Req0, 403, #{error => <<"forbidden">>}, State)
                    end;
                {error, _} ->
                    telefam_db:log_audit(<<"settings_auth_denied">>, undefined, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {401, <<"denied">>}),
                    reply_json(Req0, 401, #{error => <<"unauthorized">>}, State)
            end
    end.

dispatch(settings_all, Req0, UserId, Role, DeviceHash, _DeviceHashHex, IpHmac, _IpHmacHex, State) ->
    case cowboy_req:method(Req0) of
        <<"GET">> ->
            case telefam_db:get_user_profile(UserId, Role) of
                {ok, Profile} ->
                    reply_json(Req0, 200, #{profile => Profile}, State);
                _ ->
                    reply_json(Req0, 404, #{error => <<"not_found">>}, State)
            end;
        <<"PUT">> ->
            {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 8192}),
            case decode_json(Body) of
                {ok, Map} when is_map(Map) ->
                    case validate_settings_payload(Map) of
                        {ok, CleanSettings} ->
                            case telefam_db:update_all_settings(UserId, Role, CleanSettings) of
                                {ok, UpdatedProfile} ->
                                    telefam_db:log_audit(<<"settings_update">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/settings/all">>, {200, <<"success">>}),
                                    reply_json(Req1, 200, #{profile => UpdatedProfile}, State);
                                _ ->
                                    reply_json(Req1, 400, #{error => <<"settings_update_failed">>}, State)
                            end;
                        {error, Code} ->
                            reply_json(Req1, 400, #{error => Code}, State)
                    end;
                _ ->
                    reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(data_export, Req0, UserId, Role, DeviceHash, _DeviceHashHex, IpHmac, _IpHmacHex, State) ->
    case cowboy_req:method(Req0) of
        <<"POST">> ->
            case telefam_db:export_user_data(UserId, Role) of
                {ok, ExportPayload} ->
                    telefam_db:log_audit(<<"account_data_export">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/account/data-export">>, {200, <<"success">>}),
                    reply_json(Req0, 200, ExportPayload, State);
                _ ->
                    reply_json(Req0, 404, #{error => <<"not_found">>}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(delete_send_otp, Req0, UserId, Role, DeviceHash, DeviceHashHex, IpHmac, IpHmacHex, State) ->
    case cowboy_req:method(Req0) of
        <<"POST">> ->
            case telefam_db:get_auth_method_and_phone(UserId, Role) of
                {ok, #{auth_method := <<"phone">>, phone := Phone, phone_hmac := PhoneHmac}} when Phone =/= <<>> ->
                    Pepper = telefam_crypto:pepper(),
                    PhoneHmacHex = telefam_crypto:hmac_sha256_hex(Pepper, Phone),
                    case telefam_rate_limiter:check_otp_limit(DeviceHashHex, IpHmacHex, PhoneHmacHex) of
                        {true, false, ResendSec} ->
                            Otp = telefam_crypto:generate_otp(),
                            OtpHash = telefam_crypto:hmac_sha256_bin(Pepper, <<Phone/binary, ":", Otp/binary>>),
                            ok = telefam_db:create_otp_challenge(PhoneHmac, DeviceHash, IpHmac, OtpHash),
                            telefam_db:log_audit(<<"delete_otp_send">>, UserId, DeviceHash, IpHmac, PhoneHmac, <<"/api/v1/account/delete/send-otp">>, {200, <<"success">>}),
                            reply_json(Req0, 200, #{
                                status => <<"sent">>,
                                resend_after_seconds => ResendSec,
                                in_hourly_cooldown => false
                            }, State);
                        {false, InHourly, RetryAfter} ->
                            telefam_db:log_audit(<<"delete_otp_send">>, UserId, DeviceHash, IpHmac, PhoneHmac, <<"/api/v1/account/delete/send-otp">>, {429, <<"rate_limited">>}),
                            reply_json(Req0, 429, #{
                                error => <<"rate_limited">>,
                                in_hourly_cooldown => InHourly,
                                retry_after_seconds => RetryAfter
                            }, State)
                    end;
                _ ->
                    reply_json(Req0, 400, #{error => <<"phone_verification_not_applicable">>}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(delete_account, Req0, UserId, Role, DeviceHash, _DeviceHashHex, IpHmac, _IpHmacHex, State) ->
    case cowboy_req:method(Req0) of
        <<"POST">> ->
            {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 8192}),
            case decode_json(Body) of
                {ok, Map} when is_map(Map) ->
                    Reason = sanitize_text(maps:get(<<"reason">>, Map, <<"other">>), 280),
                    case telefam_db:verify_account_ownership_for_delete(UserId, DeviceHash, Map, Role) of
                        ok ->
                            {ok, PurgeAtIso, PurgeAtEpoch} = telefam_db:schedule_account_deletion(UserId, Role, Reason),
                            telefam_db:log_audit(<<"account_delete_scheduled">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/account/delete/verify-and-schedule">>, {200, <<"success">>}),
                            reply_json(Req1, 200, #{
                                status => <<"scheduled_for_deletion">>,
                                purge_after_days => 30,
                                scheduled_purge_at => PurgeAtIso,
                                scheduled_purge_epoch => PurgeAtEpoch
                            }, State);
                        {error, ReasonErr} ->
                            telefam_db:log_audit(<<"account_delete_denied">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/account/delete/verify-and-schedule">>, {401, <<"denied">>}),
                            reply_json(Req1, 401, #{error => atom_to_binary(ReasonErr, utf8)}, State)
                    end;
                _ ->
                    reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end;

dispatch(support_tickets, Req0, UserId, Role, DeviceHash, _DeviceHashHex, IpHmac, _IpHmacHex, State) ->
    case cowboy_req:method(Req0) of
        <<"GET">> ->
            {ok, Tickets} = telefam_db:list_support_tickets(UserId, Role),
            reply_json(Req0, 200, #{tickets => Tickets}, State);
        <<"POST">> ->
            {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 8192}),
            case decode_json(Body) of
                {ok, #{<<"kind">> := RawKind, <<"category">> := RawCat, <<"subject">> := RawSubj, <<"details">> := RawDet}}
                    when is_binary(RawKind), is_binary(RawCat), is_binary(RawSubj), is_binary(RawDet) ->
                    Kind = sanitize_ticket_kind(RawKind),
                    Cat = sanitize_ticket_category(RawCat),
                    Subj = sanitize_text(RawSubj, 100),
                    Det = sanitize_text(RawDet, 800),
                    case {Kind, Cat, byte_size(Subj) >= 3, byte_size(Det) >= 10} of
                        {invalid, _, _, _} ->
                            reply_json(Req1, 400, #{error => <<"invalid_ticket_kind">>}, State);
                        {_, invalid, _, _} ->
                            reply_json(Req1, 400, #{error => <<"invalid_ticket_category">>}, State);
                        {_, _, false, _} ->
                            reply_json(Req1, 400, #{error => <<"subject_too_short">>}, State);
                        {_, _, _, false} ->
                            reply_json(Req1, 400, #{error => <<"details_too_short">>}, State);
                        {ValidKind, ValidCat, true, true} ->
                            {ok, Ticket} = telefam_db:create_support_ticket(UserId, Role, ValidKind, ValidCat, Subj, Det),
                            telefam_db:log_audit(<<"support_ticket_created">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/support/tickets">>, {200, <<"success">>}),
                            reply_json(Req1, 200, #{ticket => Ticket}, State)
                    end;
                _ ->
                    reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
            end;
        _ ->
            reply_json(Req0, 405, #{error => <<"method_not_allowed">>}, State)
    end.

validate_settings_payload(Map) ->
    try
        PrivAcct = req_bool(maps:get(<<"private_account">>, Map, false)),
        PrivView = req_scope3(maps:get(<<"privacy_view_profile">>, Map, <<"anyone">>)),
        PrivMsgReq = req_scope3(maps:get(<<"privacy_message_request">>, Map, <<"anyone">>)),
        PrivCopyMsg = req_scope3(maps:get(<<"privacy_copy_messages">>, Map, <<"anyone">>)),
        PrivDlMedia = req_scope3(maps:get(<<"privacy_download_media">>, Map, <<"anyone">>)),
        PrivFwdMsg = req_scope3(maps:get(<<"privacy_forward_messages">>, Map, <<"anyone">>)),
        PrivShot = req_shot_scope(maps:get(<<"privacy_screenshot_chats">>, Map, <<"anyone">>)),
        PrivFolScope = req_scope3(maps:get(<<"privacy_followers_scope">>, Map, <<"anyone">>)),
        PrivFingScope = req_scope3(maps:get(<<"privacy_following_scope">>, Map, <<"anyone">>)),
        PrivSubsScope = req_scope3(maps:get(<<"privacy_subscribers_scope">>, Map, <<"anyone">>)),
        PrivOnline = req_bool(maps:get(<<"privacy_online_indicator">>, Map, true)),
        PrivTyping = req_bool(maps:get(<<"privacy_typing_indicator">>, Map, true)),
        PrivLastSeen = req_scope3(maps:get(<<"privacy_last_seen">>, Map, <<"anyone">>)),
        PrivReadRec = req_bool(maps:get(<<"privacy_read_receipts">>, Map, true)),
        PrivDeliv = req_bool(maps:get(<<"privacy_delivery_status">>, Map, true)),
        NotifPush = req_bool(maps:get(<<"notif_push">>, Map, true)),
        NotifEmail = req_bool(maps:get(<<"notif_email">>, Map, true)),
        NotifSms = req_bool(maps:get(<<"notif_sms">>, Map, false)),
        PrefSuggested = req_bool(maps:get(<<"pref_suggested_content">>, Map, true)),
        PrefLang = req_lang(maps:get(<<"pref_language">>, Map, <<"en">>)),
        PrefVideoQ = req_video_q(maps:get(<<"pref_video_quality">>, Map, <<"auto">>)),
        {ok, #{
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
        }}
    catch
        throw:invalid_param -> {error, <<"invalid_settings_value">>}
    end.

req_bool(B) when is_boolean(B) -> B;
req_bool(_) -> throw(invalid_param).

req_scope3(<<"anyone">>) -> <<"anyone">>;
req_scope3(<<"friends">>) -> <<"friends">>;
req_scope3(<<"nobody">>) -> <<"nobody">>;
req_scope3(_) -> throw(invalid_param).

req_shot_scope(<<"anyone">>) -> <<"anyone">>;
req_shot_scope(<<"nobody">>) -> <<"nobody">>;
req_shot_scope(_) -> throw(invalid_param).

req_video_q(<<"auto">>) -> <<"auto">>;
req_video_q(<<"high">>) -> <<"high">>;
req_video_q(<<"data_saver">>) -> <<"data_saver">>;
req_video_q(_) -> throw(invalid_param).

req_lang(Lang) when is_binary(Lang) ->
    Allowed = [<<"en">>, <<"sw">>, <<"fr">>, <<"es">>, <<"ar">>, <<"hi">>, <<"pt">>, <<"zh">>, <<"ja">>, <<"ko">>, <<"de">>],
    Low = string:lowercase(string:trim(Lang)),
    case lists:member(Low, Allowed) of
        true -> Low;
        false -> throw(invalid_param)
    end;
req_lang(_) -> throw(invalid_param).

sanitize_ticket_kind(<<"help">>) -> <<"help">>;
sanitize_ticket_kind(<<"problem">>) -> <<"problem">>;
sanitize_ticket_kind(_) -> invalid.

sanitize_ticket_category(Cat) when is_binary(Cat) ->
    Allowed = [<<"bug">>, <<"account">>, <<"privacy">>, <<"safety">>, <<"performance">>, <<"feedback">>, <<"other">>],
    Low = string:lowercase(string:trim(Cat)),
    case lists:member(Low, Allowed) of
        true -> Low;
        false -> invalid
    end;
sanitize_ticket_category(_) -> invalid.

sanitize_text(Bin, MaxLen) when is_binary(Bin) ->
    Clean0 = re:replace(Bin, "[<>\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]", "", [global, {return, binary}]),
    Trimmed = string:trim(Clean0),
    case byte_size(Trimmed) > MaxLen of
        true -> binary:part(Trimmed, 0, MaxLen);
        false -> Trimmed
    end;
sanitize_text(_, _) -> <<>>.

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
