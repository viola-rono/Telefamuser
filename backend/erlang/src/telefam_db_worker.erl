-module(telefam_db_worker).
-behaviour(gen_server).
-behaviour(poolboy_worker).

-export([start_link/1, init/1, handle_call/3, handle_cast/2, handle_info/2, terminate/2]).

-record(state, {conn :: pid() | undefined, args :: list()}).

start_link(Args) ->
    gen_server:start_link(?MODULE, Args, []).

init(Args) ->
    process_flag(trap_exit, true),
    case connect(Args) of
        {ok, Conn} -> {ok, #state{conn = Conn, args = Args}};
        {error, _} -> {ok, #state{conn = undefined, args = Args}}
    end.

handle_call({equery, Sql, Params}, _From, #state{conn = undefined, args = Args} = State) ->
    case connect(Args) of
        {ok, Conn} ->
            Res = epgsql:equery(Conn, Sql, Params),
            {reply, Res, State#state{conn = Conn}};
        Err ->
            {reply, Err, State}
    end;
handle_call({equery, Sql, Params}, _From, #state{conn = Conn} = State) ->
    Res = epgsql:equery(Conn, Sql, Params),
    {reply, Res, State};
handle_call({with_transaction, Fun}, _From, #state{conn = undefined, args = Args} = State) ->
    case connect(Args) of
        {ok, Conn} ->
            Res = epgsql:with_transaction(Conn, Fun),
            {reply, Res, State#state{conn = Conn}};
        Err ->
            {reply, Err, State}
    end;
handle_call({with_transaction, Fun}, _From, #state{conn = Conn} = State) ->
    Res = epgsql:with_transaction(Conn, Fun),
    {reply, Res, State}.

handle_cast(_Msg, State) ->
    {noreply, State}.

handle_info({'EXIT', Conn, _Reason}, #state{conn = Conn} = State) ->
    {noreply, State#state{conn = undefined}};
handle_info(_Info, State) ->
    {noreply, State}.

terminate(_Reason, #state{conn = undefined}) -> ok;
terminate(_Reason, #state{conn = Conn}) ->
    epgsql:close(Conn),
    ok.

env_or_default(Key, Default) ->
    case os:getenv(Key) of
        false -> Default;
        "" -> Default;
        Val -> Val
    end.

connect(Args) ->
    Host = proplists:get_value(host, Args, "127.0.0.1"),
    Port = proplists:get_value(port, Args, 5432),
    Db = proplists:get_value(database, Args, "telefam"),
    User = proplists:get_value(username, Args, "telefam_app"),
    Pass = env_or_default("PG_PASSWORD", ""),
    TcpOpts = case env_or_default("PG_IP_FAMILY", "inet") of
        "inet6" -> [inet6];
        _ -> []
    end,
    epgsql:connect(#{
        host => Host,
        port => Port,
        username => User,
        password => Pass,
        database => Db,
        tcp_opts => TcpOpts,
        timeout => 5000
    }).
