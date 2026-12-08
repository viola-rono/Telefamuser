-module(telefam_purge_worker).
-behaviour(gen_server).

-export([start_link/0, init/1, handle_call/3, handle_cast/2, handle_info/2, terminate/2]).

-define(PURGE_INTERVAL_MS, 3600000).

start_link() ->
    gen_server:start_link({local, ?MODULE}, ?MODULE, [], []).

init([]) ->
    erlang:send_after(15000, self(), run_purge),
    {ok, #{}}.

handle_call(_Req, _From, State) ->
    {reply, ok, State}.

handle_cast(_Msg, State) ->
    {noreply, State}.

handle_info(run_purge, State) ->
    catch do_purge(),
    erlang:send_after(?PURGE_INTERVAL_MS, self(), run_purge),
    {noreply, State};
handle_info(_Info, State) ->
    {noreply, State}.

terminate(_Reason, _State) ->
    ok.

do_purge() ->
    case telefam_db:purge_expired_accounts() of
        {ok, PurgedIds, MediaFiles} ->
            MediaDir = case os:getenv("MEDIA_STORAGE_DIR") of
                false -> "/var/lib/telefam/media";
                "" -> "/var/lib/telefam/media";
                Dir -> Dir
            end,
            lists:foreach(fun(Fname) ->
                Path = filename:join(MediaDir, binary_to_list(Fname)),
                _ = file:delete(Path)
            end, MediaFiles),
            lists:foreach(fun(Uid) ->
                telefam_db:log_audit(<<"account_purged_30d">>, Uid, undefined, undefined, undefined, <<"internal://purge_worker">>, {200, <<"success">>})
            end, PurgedIds);
        _ ->
            ok
    end.
