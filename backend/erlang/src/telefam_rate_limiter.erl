-module(telefam_rate_limiter).

-export([init_ets/0, check_burst/1, check_otp_limit/3]).

-define(BURST_TABLE, telefam_burst_rl).

init_ets() ->
    case ets:info(?BURST_TABLE) of
        undefined ->
            ets:new(?BURST_TABLE, [named_table, public, set, {write_concurrency, true}, {read_concurrency, true}]);
        _ ->
            ok
    end.

%% Fast in-memory ETS sliding guard before touching PostgreSQL under DDoS/floods
check_burst(IpHmacHex) ->
    Now = erlang:system_time(second),
    Window = Now div 10,
    Key = {IpHmacHex, Window},
    Count = ets:update_counter(?BURST_TABLE, Key, {2, 1}, {Key, 0}),
    case Count =< 30 of
        true -> ok;
        false -> {error, burst_limited}
    end.

%% Authoritative 3-dimensional rate limit in PostgreSQL (60s resend -> 1h cooldown per device, IP, phone)
check_otp_limit(DeviceHashHex, IpHmacHex, PhoneHmacHex) ->
    telefam_db:consume_otp_rate_limit(DeviceHashHex, IpHmacHex, PhoneHmacHex).
