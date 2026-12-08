-module(telefam_media_worker).
-behaviour(gen_server).

-export([start_link/0, notify_new_job/0, recombine_streams/2]).
-export([init/1, handle_call/3, handle_cast/2, handle_info/2, terminate/2]).

-define(POLL_INTERVAL_MS, 1500).
-define(IMAGE_TIMEOUT_MS, 30000).
-define(VIDEO_TIMEOUT_MS, 180000).

start_link() ->
    gen_server:start_link({local, ?MODULE}, ?MODULE, [], []).

notify_new_job() ->
    gen_server:cast(?MODULE, poll_now).

recombine_streams(VideoRelPath, AudioRelPath) ->
    Root = telefam_media_processor:media_root(),
    VideoAbs = filename:absname(filename:join(Root, binary_to_list(VideoRelPath))),
    AudioAbs = filename:absname(filename:join(Root, binary_to_list(AudioRelPath))),
    OutName = <<"recombined_", (telefam_crypto:bin_to_hex(crypto:strong_rand_bytes(12)))/binary, ".mp4">>,
    OutAbs = filename:absname(filename:join(Root, binary_to_list(OutName))),
    CliBin = cli_executable(),
    Port = erlang:open_port(
        {spawn_executable, CliBin},
        [
            {args, ["recombine", VideoAbs, AudioAbs, OutAbs]},
            binary, exit_status, use_stdio, hide
        ]
    ),
    case collect_cli_output(Port, <<>>, ?VIDEO_TIMEOUT_MS) of
        {ok, JsonBin} ->
            case safe_decode_ok(JsonBin) of
                {ok, _} -> {ok, OutName};
                error -> {error, recombine_failed}
            end;
        {error, Reason} ->
            {error, Reason}
    end.

init([]) ->
    erlang:send_after(800, self(), poll_tick),
    {ok, #{busy => false}}.

handle_call(_Req, _From, State) ->
    {reply, ok, State}.

handle_cast(poll_now, State) ->
    self() ! poll_tick,
    {noreply, State};
handle_cast(_Msg, State) ->
    {noreply, State}.

handle_info(poll_tick, #{busy := true} = State) ->
    {noreply, State};
handle_info(poll_tick, #{busy := false} = State) ->
    Self = self(),
    spawn_link(fun() ->
        process_loop(Self)
    end),
    {noreply, State#{busy := true}};
handle_info({worker_idle}, State) ->
    erlang:send_after(?POLL_INTERVAL_MS, self(), poll_tick),
    {noreply, State#{busy := false}};
handle_info(_Info, State) ->
    {noreply, State}.

terminate(_Reason, _State) ->
    ok.

process_loop(ParentPid) ->
    try
        case telefam_db:claim_next_media_job() of
            {ok, Job} ->
                execute_job(Job),
                process_loop(ParentPid);
            none ->
                ParentPid ! {worker_idle}
        end
    catch
        _:_ ->
            ParentPid ! {worker_idle}
    end.

execute_job(#{
    job_id := JobId,
    post_id := PostId,
    asset_id := AssetId,
    job_kind := Kind,
    input_path := InputPath,
    declared_ext := Ext,
    trim_start_ms := TrimS,
    trim_end_ms := TrimE
}) ->
    Root = telefam_media_processor:media_root(),
    WorkDir = filename:absname(filename:join(Root, binary_to_list(AssetId))),
    ok = filelib:ensure_dir(filename:join(WorkDir, "keep")),
    CliBin = cli_executable(),
    Args = case Kind of
        <<"image">> ->
            ["image", binary_to_list(InputPath), WorkDir, binary_to_list(Ext)];
        _ ->
            ["video", binary_to_list(InputPath), WorkDir, binary_to_list(Ext),
             integer_to_list(TrimS), integer_to_list(TrimE)]
    end,
    TimeoutMs = case Kind of <<"image">> -> ?IMAGE_TIMEOUT_MS; _ -> ?VIDEO_TIMEOUT_MS end,
    Port = erlang:open_port(
        {spawn_executable, CliBin},
        [{args, Args}, binary, exit_status, use_stdio, hide]
    ),
    Result = case collect_cli_output(Port, <<>>, TimeoutMs) of
        {ok, JsonBin} ->
            case safe_decode_ok(JsonBin) of
                {ok, Map} ->
                    case Kind of
                        <<"image">> -> telefam_db:complete_media_job_image(JobId, AssetId, Map);
                        _ -> telefam_db:complete_media_job_video(JobId, AssetId, Map)
                    end,
                    _ = file:delete(binary_to_list(InputPath)),
                    ok;
                error ->
                    {error, <<"corrupt_or_invalid_media">>}
            end;
        {error, timeout} ->
            {error, <<"processing_timeout">>};
        {error, Reason} ->
            {error, Reason}
    end,
    case Result of
        ok -> ok;
        {error, ErrBin} ->
            _ = telefam_db:mark_media_job_retry(JobId, PostId, ErrBin),
            ok
    end.

collect_cli_output(Port, Acc, TimeoutMs) ->
    receive
        {Port, {data, Chunk}} ->
            collect_cli_output(Port, <<Acc/binary, Chunk/binary>>, TimeoutMs);
        {Port, {exit_status, 0}} ->
            {ok, Acc};
        {Port, {exit_status, _Code}} ->
            {error, <<"processor_failed">>}
    after TimeoutMs ->
        catch erlang:port_close(Port),
        {error, timeout}
    end.

safe_decode_ok(JsonBin) ->
    try jsx:decode(JsonBin, [return_maps]) of
        #{<<"ok">> := true} = Map -> {ok, Map};
        _ -> error
    catch
        _:_ -> error
    end.

cli_executable() ->
    case os:getenv("TELEFAM_MEDIA_CLI") of
        false ->
            case code:priv_dir(telefam_auth) of
                {error, _} -> filename:absname("../media_processor/build/telefam_media_cli");
                PrivDir -> filename:join(PrivDir, "telefam_media_cli")
            end;
        "" ->
            filename:absname("../media_processor/build/telefam_media_cli");
        Path ->
            Path
    end.
