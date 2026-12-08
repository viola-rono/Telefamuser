-module(telefam_crypto).

-export([
    init_ets/0,
    sha256_bin/1,
    sha256_hex/1,
    hmac_sha256_bin/2,
    hmac_sha256_hex/2,
    bin_to_hex/1,
    generate_otp/0,
    generate_token/0,
    constant_time_equals/2,
    verify_and_record_nonce/2,
    encryption_key/0,
    pepper/0
]).

-define(NONCE_TABLE, telefam_nonces).
-define(MAX_CLOCK_SKEW_SEC, 180).

init_ets() ->
    case ets:info(?NONCE_TABLE) of
        undefined ->
            ets:new(?NONCE_TABLE, [named_table, public, set, {write_concurrency, true}, {read_concurrency, true}]);
        _ ->
            ok
    end.

sha256_bin(Data) ->
    crypto:hash(sha256, Data).

sha256_hex(Data) ->
    bin_to_hex(sha256_bin(Data)).

hmac_sha256_bin(Key, Data) ->
    crypto:mac(hmac, sha256, Key, Data).

hmac_sha256_hex(Key, Data) ->
    bin_to_hex(hmac_sha256_bin(Key, Data)).

generate_otp() ->
    <<N:32/unsigned-integer>> = crypto:strong_rand_bytes(4),
    Code = N rem 1000000,
    list_to_binary(io_lib:format("~6..0B", [Code])).

generate_token() ->
    Bytes = crypto:strong_rand_bytes(32),
    Encoded = base64:encode(Bytes),
    NoPadding = binary:replace(Encoded, <<"=">>, <<>>, [global]),
    UrlSafe = binary:replace(binary:replace(NoPadding, <<"+">>, <<"-">>, [global]), <<"/">>, <<"_">>, [global]),
    UrlSafe.

constant_time_equals(A, B) when is_binary(A), is_binary(B), byte_size(A) =:= byte_size(B) ->
    crypto:hash_equals(A, B);
constant_time_equals(_, _) ->
    false.

verify_and_record_nonce(TimestampBin, NonceBin) when is_binary(TimestampBin), is_binary(NonceBin) ->
    Now = erlang:system_time(second),
    case catch binary_to_integer(TimestampBin) of
        Ts when is_integer(Ts), abs(Now - Ts) =< ?MAX_CLOCK_SKEW_SEC, byte_size(NonceBin) >= 12 ->
            Key = {NonceBin, Ts},
            case ets:insert_new(?NONCE_TABLE, {Key, Now}) of
                true ->
                    maybe_prune_nonces(Now),
                    ok;
                false ->
                    {error, replay_detected}
            end;
        _ ->
            {error, invalid_timestamp_or_nonce}
    end;
verify_and_record_nonce(_, _) ->
    {error, missing_replay_headers}.

maybe_prune_nonces(Now) ->
    case (Now rem 60) =:= 0 of
        true ->
            Cutoff = Now - (?MAX_CLOCK_SKEW_SEC * 2),
            ets:select_delete(?NONCE_TABLE, [{{'_', '$1'}, [{'<', '$1', Cutoff}], [true]}]);
        false ->
            ok
    end.

pepper() ->
    case os:getenv("TELEFAM_HMAC_PEPPER") of
        false -> <<"telefam-ephemeral-dev-pepper-configure-in-prod">>;
        "" -> <<"telefam-ephemeral-dev-pepper-configure-in-prod">>;
        Val -> list_to_binary(Val)
    end.

encryption_key() ->
    case os:getenv("TELEFAM_DATA_KEY") of
        false -> <<"telefam-ephemeral-dev-enc-key-configure-in-prod">>;
        "" -> <<"telefam-ephemeral-dev-enc-key-configure-in-prod">>;
        Val -> list_to_binary(Val)
    end.

bin_to_hex(Bin) ->
    list_to_binary([[io_lib:format("~2.16.0b", [B]) || <<B:8>> <= Bin]]).
