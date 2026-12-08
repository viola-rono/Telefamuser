-module(telefam_sup).
-behaviour(supervisor).

-export([start_link/0, init/1]).

start_link() ->
    supervisor:start_link({local, ?MODULE}, ?MODULE, []).

init([]) ->
    PoolSize = application:get_env(telefam_auth, db_pool_size, 32),
    MaxOverflow = application:get_env(telefam_auth, db_max_overflow, 64),
    PoolArgs = [
        {name, {local, telefam_db_pool}},
        {worker_module, telefam_db_worker},
        {size, PoolSize},
        {max_overflow, MaxOverflow}
    ],
    WorkerArgs = [
        {host, env_or_default("PG_HOST", "127.0.0.1")},
        {port, list_to_integer(env_or_default("PG_PORT", "5432"))},
        {database, env_or_default("PG_DATABASE", "telefam")},
        {username, env_or_default("PG_USER", "telefam_app")},
        {password, env_or_default("PG_PASSWORD", "")}
    ],
    SupFlags = #{
        strategy => one_for_one,
        intensity => 10,
        period => 10
    },
    PoolSpec = poolboy:child_spec(telefam_db_pool, PoolArgs, WorkerArgs),
    PurgeSpec = #{
        id => telefam_purge_worker,
        start => {telefam_purge_worker, start_link, []},
        restart => permanent,
        shutdown => 5000,
        type => worker,
        modules => [telefam_purge_worker]
    },
    MediaWorkerSpec = #{
        id => telefam_media_worker,
        start => {telefam_media_worker, start_link, []},
        restart => permanent,
        shutdown => 10000,
        type => worker,
        modules => [telefam_media_worker]
    },
    {ok, {SupFlags, [PoolSpec, PurgeSpec, MediaWorkerSpec]}}.

env_or_default(Key, Default) ->
    case os:getenv(Key) of
        false -> Default;
        "" -> Default;
        Val -> Val
    end.
