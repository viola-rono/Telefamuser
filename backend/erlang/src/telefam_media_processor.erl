-module(telefam_media_processor).

-export([
    media_root/0,
    max_media_bytes/0,
    sanitize_and_store/3,
    read_confined_media/1,
    delete_confined_media/1
]).

-define(MAX_MEDIA_BYTES, 10485760). %% 10 MB
-define(ISOLATION_TIMEOUT_MS, 8000).

max_media_bytes() -> ?MAX_MEDIA_BYTES.

media_root() ->
    Base = case os:getenv("TELEFAM_MEDIA_ROOT") of
        false -> "/var/lib/telefam/media";
        "" -> "/var/lib/telefam/media";
        Dir -> Dir
    end,
    filename:absname(Base).

sanitize_and_store(RawBytes, Kind, DeclaredExt)
  when is_binary(RawBytes), (Kind =:= <<"avatar">> orelse Kind =:= <<"cover">>) ->
    ByteLen = byte_size(RawBytes),
    case {ByteLen >= 12 andalso ByteLen =< ?MAX_MEDIA_BYTES, check_magic_bytes(RawBytes, DeclaredExt)} of
        {false, _} ->
            {error, size_limit_exceeded};
        {true, {error, Reason}} ->
            {error, Reason};
        {true, ok} ->
            run_isolated_sanitizer(RawBytes, Kind, DeclaredExt)
    end.

read_confined_media(StorageFilename) when is_binary(StorageFilename) ->
    case validate_safe_filename(StorageFilename) of
        {ok, CleanName} ->
            Root = media_root(),
            Target = filename:absname(filename:join(Root, CleanName)),
            case lists:prefix(Root ++ "/", Target) of
                true -> file:read_file(Target);
                false -> {error, path_traversal_blocked}
            end;
        error ->
            {error, invalid_filename}
    end.

delete_confined_media(StorageFilename) when is_binary(StorageFilename) ->
    case validate_safe_filename(StorageFilename) of
        {ok, CleanName} ->
            Root = media_root(),
            Target = filename:absname(filename:join(Root, CleanName)),
            case lists:prefix(Root ++ "/", Target) of
                true ->
                    _ = file:delete(Target),
                    ok;
                false ->
                    {error, path_traversal_blocked}
            end;
        error ->
            {error, invalid_filename}
    end.

check_magic_bytes(<<16#FF, 16#D8, 16#FF, _/binary>>, Ext) ->
    match_ext(Ext, [<<>>, <<"jpg">>, <<"jpeg">>]);
check_magic_bytes(<<16#89, $P, $N, $G, 16#0D, 16#0A, 16#1A, 16#0A, _/binary>>, Ext) ->
    match_ext(Ext, [<<>>, <<"png">>]);
check_magic_bytes(<<"RIFF", _:32, "WEBP", _/binary>>, Ext) ->
    match_ext(Ext, [<<>>, <<"webp">>]);
check_magic_bytes(_, _) ->
    {error, invalid_magic_bytes}.

match_ext(DeclaredExt, Allowed) ->
    Clean = string:lowercase(string:trim(DeclaredExt, leading, ".")),
    case lists:member(Clean, Allowed) of
        true -> ok;
        false -> {error, extension_mismatch}
    end.

run_isolated_sanitizer(RawBytes, Kind, DeclaredExt) ->
    Root = media_root(),
    ok = filelib:ensure_dir(filename:join(Root, "keep")),
    RandHex = telefam_crypto:bin_to_hex(crypto:strong_rand_bytes(16)),
    TmpIn = filename:join(Root, binary_to_list(<<"tmp_in_", RandHex/binary, ".bin">>)),
    FinalName = <<"tf_", RandHex/binary, ".jpg">>,
    FinalPath = filename:join(Root, binary_to_list(FinalName)),
    ScriptPath = sanitizer_script_path(),
    PythonBin = python_executable(),
    try
        ok = file:write_file(TmpIn, RawBytes),
        Port = erlang:open_port(
            {spawn_executable, PythonBin},
            [
                {args, [
                    ScriptPath,
                    TmpIn,
                    FinalPath,
                    binary_to_list(Kind),
                    binary_to_list(string:lowercase(DeclaredExt))
                ]},
                binary,
                exit_status,
                use_stdio,
                hide
            ]
        ),
        collect_port_output(Port, <<>>, FinalName, FinalPath)
    after
        _ = file:delete(TmpIn)
    end.

collect_port_output(Port, Acc, FinalName, FinalPath) ->
    receive
        {Port, {data, Chunk}} ->
            collect_port_output(Port, <<Acc/binary, Chunk/binary>>, FinalName, FinalPath);
        {Port, {exit_status, 0}} ->
            parse_sanitizer_result(Acc, FinalName, FinalPath);
        {Port, {exit_status, _Code}} ->
            _ = file:delete(FinalPath),
            {error, malicious_or_corrupt_image}
    after ?ISOLATION_TIMEOUT_MS ->
        catch erlang:port_close(Port),
        _ = file:delete(FinalPath),
        {error, media_processing_timeout}
    end.

parse_sanitizer_result(JsonBin, FinalName, FinalPath) ->
    try jsx:decode(JsonBin, [return_maps]) of
        #{<<"ok">> := true,
          <<"mime">> := Mime,
          <<"byte_size">> := ByteSize,
          <<"width">> := Width,
          <<"height">> := Height,
          <<"fingerprint_sha256">> := Fingerprint} ->
            {ok, #{
                storage_filename => FinalName,
                mime_type => Mime,
                byte_size => ByteSize,
                width => Width,
                height => Height,
                fingerprint_sha256 => Fingerprint
            }};
        _ ->
            _ = file:delete(FinalPath),
            {error, malicious_or_corrupt_image}
    catch
        _:_ ->
            _ = file:delete(FinalPath),
            {error, malicious_or_corrupt_image}
    end.

validate_safe_filename(Name) ->
    case re:run(Name, "^tf_[a-f0-9]{32}\\.jpg$", [{capture, none}]) of
        match -> {ok, binary_to_list(Name)};
        nomatch -> error
    end.

sanitizer_script_path() ->
    case code:priv_dir(telefam_auth) of
        {error, _} -> filename:absname("priv/sanitize_image.py");
        PrivDir -> filename:join(PrivDir, "sanitize_image.py")
    end.

python_executable() ->
    case os:find_executable("python3") of
        false -> "/usr/bin/python3";
        Path -> Path
    end.
