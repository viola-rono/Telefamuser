-module(telefam_post_handler).

-export([init/2]).

-define(MAX_VIDEO_UPLOAD_BYTES, 209715200). %% 200 MB
-define(MAX_IMAGE_UPLOAD_BYTES, 10485760).  %% 10 MB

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
            log_media_upload_failure(Action, invalid_device_binding),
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
                    telefam_db:log_audit(<<"post_auth_denied">>, undefined, DeviceHash, IpHmac, undefined, cowboy_req:path(Req0), {401, <<"denied">>}),
                    reply_json(Req0, 401, #{error => <<"unauthorized">>}, State)
            end
    end.

dispatch(media_upload, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    Endpoint = <<"/api/v1/media/upload">>,
    KindHeader = string:lowercase(cowboy_req:header(<<"x-media-kind">>, Req0, <<"image">>)),
    ExtHeader = string:lowercase(cowboy_req:header(<<"x-media-ext">>, Req0, <<"jpg">>)),
    IdemKey = cowboy_req:header(<<"x-idempotency-key">>, Req0, telefam_crypto:bin_to_hex(crypto:strong_rand_bytes(16))),
    TrimS = safe_int_header(cowboy_req:header(<<"x-trim-start-ms">>, Req0, <<"0">>)),
    TrimE = safe_int_header(cowboy_req:header(<<"x-trim-end-ms">>, Req0, <<"0">>)),
    MaxBytes = case KindHeader of
        <<"video">> -> ?MAX_VIDEO_UPLOAD_BYTES;
        _ -> ?MAX_IMAGE_UPLOAD_BYTES
    end,
    Root = telefam_media_processor:media_root(),
    ok = filelib:ensure_dir(filename:join(Root, "keep")),
    RandHex = telefam_crypto:bin_to_hex(crypto:strong_rand_bytes(16)),
    CleanExt = sanitize_ext(ExtHeader, KindHeader),
    RawFilename = <<"raw_", RandHex/binary, ".", CleanExt/binary>>,
    RawPath = filename:absname(filename:join(Root, binary_to_list(RawFilename))),

    case stream_body_to_file(Req0, RawPath, MaxBytes) of
        {ok, ByteCount, HeadBytes, OrigShaHex, Req1} ->
            case check_magic_bytes(HeadBytes, KindHeader, CleanExt) of
                {ok, CanonicalMime, CanonicalExt} ->
                    Meta = #{
                        storage_filename => RawFilename,
                        mime_type => CanonicalMime,
                        canonical_ext => CanonicalExt,
                        original_sha256 => OrigShaHex,
                        byte_size => ByteCount,
                        input_path => list_to_binary(RawPath),
                        trim_start_ms => TrimS,
                        trim_end_ms => TrimE
                    },
                    {ok, Registered} = telefam_db:register_uploaded_media_asset(UserId, Role, KindHeader, Meta, IdemKey),
                    telefam_media_worker:notify_new_job(),
                    telefam_db:log_audit(<<"post_media_uploaded">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {200, <<"success">>}),
                    reply_json(Req1, 200, Registered, State);
                {error, Reason} ->
                    _ = file:delete(RawPath),
                    telefam_db:log_audit(<<"post_media_rejected_magic">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {422, <<"denied">>}),
                    reply_json(Req1, 422, #{error => Reason}, State)
            end;
        {error, file_too_large, Req1} ->
            _ = file:delete(RawPath),
            telefam_db:log_audit(<<"post_media_too_large">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {413, <<"denied">>}),
            reply_json(Req1, 413, #{error => <<"file_too_large">>}, State);
        {error, _, Req1} ->
            _ = file:delete(RawPath),
            logger:warning("media_upload_failed category=stream_read_failed"),
            reply_json(Req1, 400, #{error => <<"upload_failed">>}, State)
    end;

dispatch(create_post, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    Endpoint = <<"/api/v1/posts">>,
    {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 131072}),
    case decode_json(Body) of
        {ok, Map} ->
            case validate_and_sanitize_post(Map) of
                {ok, CleanPost, Attachments} ->
                    {ok, Result} = telefam_db:create_post(UserId, Role, CleanPost, Attachments),
                    telefam_media_worker:notify_new_job(),
                    telefam_db:log_audit(<<"post_created">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {201, <<"success">>}),
                    reply_json(Req1, 201, Result, State);
                {error, ErrCode} ->
                    telefam_db:log_audit(<<"post_create_denied">>, UserId, DeviceHash, IpHmac, undefined, Endpoint, {400, <<"denied">>}),
                    reply_json(Req1, 400, #{error => ErrCode}, State)
            end;
        error ->
            reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
    end;

dispatch(post_status, Req0, UserId, Role, _DeviceHash, _IpHmac, State) ->
    PostId = cowboy_req:binding(post_id, Req0, <<>>),
    case is_uuid(PostId) of
        true ->
            case telefam_db:get_post_status(UserId, Role, PostId) of
                {ok, StatusMap} -> reply_json(Req0, 200, StatusMap, State);
                {error, not_found} -> reply_json(Req0, 404, #{error => <<"not_found">>}, State)
            end;
        false ->
            reply_json(Req0, 400, #{error => <<"invalid_post_id">>}, State)
    end;

dispatch(media_recombine, Req0, UserId, Role, DeviceHash, IpHmac, State) ->
    {ok, Body, Req1} = cowboy_req:read_body(Req0, #{length => 16384}),
    case decode_json(Body) of
        {ok, #{<<"asset_id">> := AssetId}} when is_binary(AssetId) ->
            case is_uuid(AssetId) of
                true ->
                    case telefam_db:get_media_asset_for_recombine(UserId, Role, AssetId) of
                        {ok, VideoFile, AudioFile} ->
                            case telefam_media_worker:recombine_streams(VideoFile, AudioFile) of
                                {ok, OutName} ->
                                    ok = telefam_db:save_recombined_video(UserId, Role, AssetId, OutName),
                                    telefam_db:log_audit(<<"media_recombine">>, UserId, DeviceHash, IpHmac, undefined, <<"/api/v1/media/recombine">>, {200, <<"success">>}),
                                    reply_json(Req1, 200, #{ok => true, recombined_filename => OutName}, State);
                                {error, _} ->
                                    reply_json(Req1, 500, #{error => <<"recombine_failed">>}, State)
                            end;
                        {error, not_found} ->
                            reply_json(Req1, 404, #{error => <<"not_found">>}, State)
                    end;
                false ->
                    reply_json(Req1, 400, #{error => <<"invalid_asset_id">>}, State)
            end;
        _ ->
            reply_json(Req1, 400, #{error => <<"bad_request">>}, State)
    end;

dispatch(asset_subtitles, Req0, UserId, Role, _DeviceHash, _IpHmac, State) ->
    AssetId = cowboy_req:binding(asset_id, Req0, <<>>),
    case is_uuid(AssetId) of
        true ->
            {ok, Tracks} = telefam_db:get_asset_subtitles(UserId, Role, AssetId),
            reply_json(Req0, 200, #{asset_id => AssetId, tracks => Tracks}, State);
        false ->
            reply_json(Req0, 400, #{error => <<"invalid_asset_id">>}, State)
    end;

dispatch(fingerprint_search, Req0, UserId, Role, _DeviceHash, _IpHmac, State) ->
    Qs = cowboy_req:parse_qs(Req0),
    QueryHex = string:lowercase(proplists:get_value(<<"hash">>, Qs, <<>>)),
    Kind = string:lowercase(proplists:get_value(<<"kind">>, Qs, <<"image">>)),
    case re:run(QueryHex, "^[a-f0-9]{16,64}$", [{capture, none}]) of
        match ->
            {ok, Matches} = telefam_db:search_fingerprints(UserId, Role, QueryHex, Kind),
            reply_json(Req0, 200, #{matches => Matches}, State);
        nomatch ->
            reply_json(Req0, 400, #{error => <<"invalid_fingerprint_hex">>}, State)
    end.

stream_body_to_file(Req0, DestPath, MaxBytes) ->
    case file:open(DestPath, [write, raw, binary]) of
        {ok, Fd} ->
            HashCtx = crypto:hash_init(sha256),
            Res = stream_chunks(Req0, Fd, HashCtx, 0, <<>>, MaxBytes),
            _ = file:close(Fd),
            Res;
        {error, _} ->
            {error, open_failed, Req0}
    end.

stream_chunks(Req0, Fd, HashCtx, Total, HeadAcc, MaxBytes) ->
    case cowboy_req:read_body(Req0, #{length => 1048576}) of
        {ok, Chunk, Req1} ->
            NewTotal = Total + byte_size(Chunk),
            case NewTotal > MaxBytes of
                true ->
                    {error, file_too_large, Req1};
                false ->
                    ok = file:write(Fd, Chunk),
                    Hash1 = crypto:hash_update(HashCtx, Chunk),
                    DigestHex = telefam_crypto:bin_to_hex(crypto:hash_final(Hash1)),
                    Head1 = append_head(HeadAcc, Chunk, 64),
                    {ok, NewTotal, Head1, DigestHex, Req1}
            end;
        {more, Chunk, Req1} ->
            NewTotal = Total + byte_size(Chunk),
            case NewTotal > MaxBytes of
                true ->
                    {error, file_too_large, Req1};
                false ->
                    ok = file:write(Fd, Chunk),
                    Hash1 = crypto:hash_update(HashCtx, Chunk),
                    Head1 = append_head(HeadAcc, Chunk, 64),
                    stream_chunks(Req1, Fd, Hash1, NewTotal, Head1, MaxBytes)
            end
    end.

append_head(Head, _Chunk, Limit) when byte_size(Head) >= Limit -> Head;
append_head(Head, Chunk, Limit) ->
    Take = min(Limit - byte_size(Head), byte_size(Chunk)),
    <<Head/binary, (binary:part(Chunk, 0, Take))/binary>>.

check_magic_bytes(<<16#FF, 16#D8, 16#FF, _/binary>>, <<"image">>, _) ->
    {ok, <<"image/jpeg">>, <<"jpg">>};
check_magic_bytes(<<16#89, $P, $N, $G, 16#0D, 16#0A, 16#1A, 16#0A, _/binary>>, <<"image">>, _) ->
    {ok, <<"image/png">>, <<"png">>};
check_magic_bytes(<<"RIFF", _:32, "WEBP", _/binary>>, <<"image">>, _) ->
    {ok, <<"image/webp">>, <<"webp">>};
check_magic_bytes(<<_:32, "ftyp", Brand:4/binary, _/binary>>, <<"video">>, _) ->
    Mime = case Brand of <<"qt  ">> -> <<"video/quicktime">>; _ -> <<"video/mp4">> end,
    {ok, Mime, case Brand of <<"qt  ">> -> <<"mov">>; _ -> <<"mp4">> end};
check_magic_bytes(<<16#1A, 16#45, 16#DF, 16#A3, _/binary>>, <<"video">>, Ext) ->
    case Ext of
        <<"mkv">> -> {ok, <<"video/x-matroska">>, <<"mkv">>};
        _ -> {ok, <<"video/webm">>, <<"webm">>}
    end;
check_magic_bytes(<<"WEBVTT", _/binary>>, <<"subtitle">>, _) ->
    {ok, <<"text/vtt">>, <<"vtt">>};
check_magic_bytes(_, <<"subtitle">>, <<"srt">>) ->
    {ok, <<"application/x-subrip">>, <<"srt">>};
check_magic_bytes(_, _, _) ->
    {error, <<"invalid_magic_bytes">>}.

validate_and_sanitize_post(Map) ->
    Text = sanitize_text(maps:get(<<"text">>, Map, <<>>), true, 4000),
    Desc = sanitize_text(maps:get(<<"description">>, Map, <<>>), true, 2200),
    RawTags = maps:get(<<"hashtags">>, Map, []),
    Audience = validate_audience(maps:get(<<"audience">>, Map, <<"public">>)),
    FontId = validate_font_id(maps:get(<<"font_id">>, Map, <<"plus_jakarta">>)),
    FontSize = max(13, min(34, safe_int(maps:get(<<"font_size_sp">>, Map, 18)))),
    TextColor = validate_hex_color(maps:get(<<"text_color_hex">>, Map, <<"#FFFFFF">>)),
    IsBold = maps:get(<<"is_bold">>, Map, false) =:= true,
    IsItalic = maps:get(<<"is_italic">>, Map, false) =:= true,
    IsUnderline = maps:get(<<"is_underline">>, Map, false) =:= true,
    RawBgId = sanitize_text(maps:get(<<"background_id">>, Map, <<"none">>), false, 32),
    TrimStart = max(0, safe_int(maps:get(<<"trim_start_ms">>, Map, 0))),
    TrimEnd = max(0, safe_int(maps:get(<<"trim_end_ms">>, Map, 0))),
    RawAtts = maps:get(<<"attachments">>, Map, []),

    case is_list(RawAtts) andalso length(RawAtts) =< 20 of
        false ->
            {error, <<"too_many_attachments">>};
        true ->
            CleanTags = sanitize_hashtags(RawTags),
            Atts = lists:filtermap(fun(Item) ->
                case Item of
                    #{<<"asset_id">> := Aid} when is_binary(Aid) ->
                        case is_uuid(Aid) of
                            true ->
                                ThumbId = case maps:get(<<"thumbnail_asset_id">>, Item, <<>>) of
                                    T when is_binary(T) -> case is_uuid(T) of true -> T; false -> <<>> end;
                                    _ -> <<>>
                                end,
                                {true, #{
                                    asset_id => Aid,
                                    thumbnail_asset_id => ThumbId,
                                    selected_thumb_index => max(0, safe_int(maps:get(<<"selected_thumb_index">>, Item, 0))),
                                    caption => sanitize_text(maps:get(<<"caption">>, Item, <<>>), false, 300)
                                }};
                            false -> false
                        end;
                    _ -> false
                end
            end, RawAtts),

            %% Server-side mirror of silent background auto-removal when exceeding 160 chars or adding media
            EffBg = case {length(Atts) > 0, string:length(Text) > 160} of
                {true, _} -> <<"none">>;
                {_, true} -> <<"none">>;
                {false, false} -> RawBgId
            end,

            case {Text =:= <<>>, Desc =:= <<>>, Atts =:= []} of
                {true, true, true} ->
                    {error, <<"empty_post">>};
                _ ->
                    {ok, #{
                        text => Text,
                        description => Desc,
                        hashtags => CleanTags,
                        audience => Audience,
                        font_id => FontId,
                        font_size_sp => FontSize,
                        text_color_hex => TextColor,
                        is_bold => IsBold,
                        is_italic => IsItalic,
                        is_underline => IsUnderline,
                        background_id => EffBg,
                        trim_start_ms => TrimStart,
                        trim_end_ms => TrimEnd
                    }, Atts}
            end
    end.

validate_audience(<<"friends">>) -> <<"friends">>;
validate_audience(<<"subscribers">>) -> <<"subscribers">>;
validate_audience(<<"nobody">>) -> <<"nobody">>;
validate_audience(_) -> <<"public">>.

validate_font_id(Id) when is_binary(Id) ->
    Allowed = [<<"plus_jakarta">>, <<"poppins">>, <<"inter">>, <<"jetbrains_mono">>, <<"playfair">>,
               <<"montserrat">>, <<"space_grotesk">>, <<"pacifico">>, <<"lora">>, <<"oswald">>],
    case lists:member(Id, Allowed) of
        true -> Id;
        false -> <<"plus_jakarta">>
    end;
validate_font_id(_) -> <<"plus_jakarta">>.

validate_hex_color(Hex) when is_binary(Hex) ->
    case re:run(Hex, "^#[A-Fa-f0-9]{6}$", [{capture, none}]) of
        match -> Hex;
        nomatch -> <<"#FFFFFF">>
    end;
validate_hex_color(_) -> <<"#FFFFFF">>.

sanitize_hashtags(List) when is_list(List) ->
    lists:sublist([clean_tag(T) || T <- List, is_binary(T), byte_size(T) >= 2], 15);
sanitize_hashtags(_) -> [].

clean_tag(T) ->
    T1 = string:lowercase(string:trim(T, leading, "#")),
    re:replace(T1, "[^a-z0-9_]", "", [global, {return, binary}]).

sanitize_ext(<<"jpeg">>, <<"image">>) -> <<"jpg">>;
sanitize_ext(<<"jpg">>, <<"image">>) -> <<"jpg">>;
sanitize_ext(<<"png">>, <<"image">>) -> <<"png">>;
sanitize_ext(<<"webp">>, <<"image">>) -> <<"webp">>;
sanitize_ext(<<"mov">>, <<"video">>) -> <<"mov">>;
sanitize_ext(<<"webm">>, <<"video">>) -> <<"webm">>;
sanitize_ext(<<"mkv">>, <<"video">>) -> <<"mkv">>;
sanitize_ext(<<"vtt">>, <<"subtitle">>) -> <<"vtt">>;
sanitize_ext(<<"srt">>, <<"subtitle">>) -> <<"srt">>;
sanitize_ext(_, <<"video">>) -> <<"mp4">>;
sanitize_ext(_, <<"subtitle">>) -> <<"vtt">>;
sanitize_ext(_, _) -> <<"jpg">>.

sanitize_text(Bin, AllowNewlines, MaxChars) when is_binary(Bin) ->
    Clean0 = re:replace(Bin, "[<>\\x00-\\x08\\x0B-\\x1F\\x7F]", "", [global, {return, binary}]),
    Clean1 = case AllowNewlines of
        true -> Clean0;
        false -> re:replace(Clean0, "[\\r\\n]+", " ", [global, {return, binary}])
    end,
    Trimmed = string:trim(Clean1),
    case byte_size(Trimmed) > MaxChars of
        true -> binary:part(Trimmed, 0, MaxChars);
        false -> Trimmed
    end;
sanitize_text(_, _, _) -> <<>>.

safe_int(N) when is_integer(N) -> N;
safe_int(_) -> 0.

safe_int_header(Bin) ->
    try binary_to_integer(string:trim(Bin)) catch _:_ -> 0 end.

is_uuid(Bin) ->
    case re:run(Bin, "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$", [{capture, none}]) of
        match -> true;
        nomatch -> false
    end.

decode_json(Bin) ->
    try jsx:decode(Bin, [return_maps]) of
        M when is_map(M) -> {ok, M};
        _ -> error
    catch
        _:_ -> error
    end.

extract_bearer(Req) ->
    case cowboy_req:header(<<"authorization">>, Req, <<>>) of
        <<"Bearer ", Token/binary>> when byte_size(Token) >= 16 -> {ok, Token};
        _ -> error
    end.

log_media_upload_failure(media_upload, invalid_device_binding) ->
    logger:warning("media_upload_failed category=invalid_device_binding");
log_media_upload_failure(_, _) ->
    ok.

format_ip({{A, B, C, D}, _Port}) ->
    list_to_binary(io_lib:format("~B.~B.~B.~B", [A, B, C, D]));
format_ip({Addr, _Port}) ->
    list_to_binary(inet:ntoa(Addr)).

reply_json(Req0, Status, Map, State) ->
    Body = jsx:encode(Map),
    Headers = #{
        <<"content-type">> => <<"application/json; charset=utf-8">>,
        <<"cache-control">> => <<"no-store">>,
        <<"x-content-type-options">> => <<"nosniff">>
    },
    Req1 = cowboy_req:reply(Status, Headers, Body, Req0),
    {ok, Req1, State}.
