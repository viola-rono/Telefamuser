-module(telefam_web_profile_handler).

-export([init/2]).

init(Req0, State) ->
    PeerIp = format_ip(cowboy_req:peer(Req0)),
    IpHmacHex = telefam_crypto:hmac_sha256_hex(telefam_crypto:pepper(), PeerIp),
    case telefam_rate_limiter:check_burst(IpHmacHex) of
        {error, burst_limited} ->
            Req1 = cowboy_req:reply(429, security_headers(<<"text/plain; charset=utf-8">>), <<"Error has occurred, try again later">>, Req0),
            {ok, Req1, State};
        ok ->
            handle_browser_profile(Req0, State)
    end.

handle_browser_profile(Req0, State) ->
    RawHandle = case cowboy_req:binding(username, Req0, <<>>) of
        <<>> -> cowboy_req:binding(handle, Req0, <<>>);
        U -> U
    end,
    Handle = strip_leading_at(RawHandle),
    case is_valid_handle(Handle) of
        false ->
            Req1 = cowboy_req:reply(404, security_headers(<<"text/html; charset=utf-8">>), not_found_html(), Req0),
            {ok, Req1, State};
        true ->
            case telefam_db:get_web_profile_preview(Handle) of
                {ok, #{display_name := DisplayName, username := Username, bio := Bio}} ->
                    Html = render_profile_html(DisplayName, Username, Bio),
                    Req1 = cowboy_req:reply(200, security_headers(<<"text/html; charset=utf-8">>), Html, Req0),
                    {ok, Req1, State};
                {error, not_found} ->
                    Html = render_profile_html(<<"Telefam Member">>, Handle, <<"Open this profile inside the Telefam app.">>),
                    Req1 = cowboy_req:reply(200, security_headers(<<"text/html; charset=utf-8">>), Html, Req0),
                    {ok, Req1, State}
            end
    end.

strip_leading_at(<<"@", Rest/binary>>) -> string:lowercase(Rest);
strip_leading_at(Bin) -> string:lowercase(Bin).

is_valid_handle(Bin) when is_binary(Bin), byte_size(Bin) >= 4, byte_size(Bin) =< 30 ->
    case re:run(Bin, "^[a-z][a-z0-9_]{3,29}$", [{capture, none}]) of
        match -> true;
        nomatch -> false
    end;
is_valid_handle(_) -> false.

render_profile_html(DisplayName, Username, Bio) ->
    SafeName = escape_html(DisplayName),
    SafeUser = escape_html(Username),
    SafeBio = escape_html(Bio),
    AppDeepLink = <<"telefam://profile/", SafeUser/binary>>,
    AndroidIntent = <<"intent://profile/", SafeUser/binary, "#Intent;scheme=telefam;package=com.developersforrum.company.app;end">>,
    Initial = case SafeName of
        <<C, _/binary>> when C >= $a, C =< $z -> <<(C - 32)>>;
        <<C, _/binary>> -> <<C>>;
        _ -> <<"T">>
    end,
    iolist_to_binary([
        <<"<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\">">>,
        <<"<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">">>,
        <<"<title>">>, SafeName, <<" (@">>, SafeUser, <<") - Telefam</title>">>,
        <<"<style>">>,
        <<"*{box-sizing:border-box;}body{margin:0;background:radial-gradient(circle at top,#3b0710 0%,#09090b 52%);color:#f8fafc;font-family:-apple-system,BlinkMacSystemFont,Segoe UI,Roboto,sans-serif;display:flex;align-items:center;justify-content:center;min-height:100vh;padding:24px;}">>,
        <<".card{max-width:420px;width:100%;background:#121216;border:1px solid #27272a;border-radius:30px;overflow:hidden;text-align:center;box-shadow:0 24px 60px rgba(0,0,0,.65);}">>,
        <<".banner{height:104px;background:linear-gradient(135deg,#d30712,#7f050b);position:relative;display:flex;align-items:center;justify-content:center;}">>,
        <<".brand{font-size:14px;font-weight:800;letter-spacing:.6px;color:#fff;opacity:.92;text-transform:uppercase;}">>,
        <<".body{padding:0 24px 28px;}">>,
        <<".avatar{width:92px;height:92px;border-radius:50%;background:linear-gradient(135deg,#e50914,#991b1b);color:#fff;font-size:36px;font-weight:800;display:flex;align-items:center;justify-content:center;margin:-46px auto 14px;border:4px solid #121216;position:relative;z-index:2;}">>,
        <<"h1{margin:0 0 4px;font-size:24px;font-weight:800;color:#fff;}">>,
        <<".handle{color:#a1a1aa;font-size:15px;margin:0 0 14px;font-family:ui-monospace,monospace;}">>,
        <<".bio{color:#d4d4d8;font-size:14px;line-height:1.5;margin:0 0 24px;}">>,
        <<".btn{display:block;width:100%;background:#d30712;color:#fff;text-decoration:none;font-weight:700;font-size:16px;padding:15px 20px;border-radius:999px;margin-bottom:10px;box-shadow:0 10px 25px rgba(211,7,18,.35);}">>,
        <<".alt{display:block;width:100%;background:#1e1e24;color:#e4e4e7;font-size:14px;font-weight:600;padding:13px 20px;border-radius:999px;text-decoration:none;border:1px solid #2e2e36;}">>,
        <<"</style></head><body><main class=\"card\">">>,
        <<"<div class=\"banner\"><span class=\"brand\">Telefam</span></div>">>,
        <<"<div class=\"body\">">>,
        <<"<div class=\"avatar\">">>, Initial, <<"</div>">>,
        <<"<h1>">>, SafeName, <<"</h1>">>,
        <<"<p class=\"handle\">@">>, SafeUser, <<"</p>">>,
        <<"<p class=\"bio\">">>, SafeBio, <<"</p>">>,
        <<"<a class=\"btn\" href=\"">>, AppDeepLink, <<"\">Open in Telefam</a>">>,
        <<"<a class=\"alt\" href=\"">>, AndroidIntent, <<"\">Launch Android App</a>">>,
        <<"</div></main></body></html>">>
    ]).

not_found_html() ->
    <<"<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>Telefam</title></head><body style=\"background:#09090b;color:#fff;font-family:sans-serif;text-align:center;padding:64px;\"><h1>Profile Not Found</h1></body></html>">>.

escape_html(Bin) when is_binary(Bin) ->
    B1 = binary:replace(Bin, <<"&">>, <<"&amp;">>, [global]),
    B2 = binary:replace(B1, <<"<">>, <<"&lt;">>, [global]),
    B3 = binary:replace(B2, <<">">>, <<"&gt;">>, [global]),
    B4 = binary:replace(B3, <<"\"">>, <<"&quot;">>, [global]),
    binary:replace(B4, <<"'">>, <<"&#39;">>, [global]);
escape_html(_) -> <<>>.

security_headers(ContentType) ->
    #{
        <<"content-type">> => ContentType,
        <<"cache-control">> => <<"no-store">>,
        <<"x-content-type-options">> => <<"nosniff">>,
        <<"x-frame-options">> => <<"DENY">>,
        <<"content-security-policy">> => <<"default-src 'none'; style-src 'unsafe-inline';">>,
        <<"strict-transport-security">> => <<"max-age=31536000; includeSubDomains">>
    }.

format_ip({{A, B, C, D}, _Port}) ->
    list_to_binary(io_lib:format("~B.~B.~B.~B", [A, B, C, D]));
format_ip({Addr, _Port}) ->
    list_to_binary(inet:ntoa(Addr)).
