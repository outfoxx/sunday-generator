"""HTTP behavior shared by generated server adapters, independent of their client runtimes."""
import argparse
import http.client
import json
import time
from contextlib import ExitStack, closing
from urllib.parse import urlsplit


def check_uuids(get):
    identifier = "aabbccdd-1122-3344-5566-778899aabbcc"
    fallback = "abcdefab-1122-3344-5566-778899aabbcc"
    path = "/ids/" + identifier

    def accepted(uri, headers, expected):
        status, _, body = get(uri, headers)
        assert status == 200, (uri, status, body)
        values, calls = body.decode().rsplit("|", 1)
        assert values == expected, (uri, expected, values)
        return int(calls)

    defaults = f"{identifier.upper()}|absent|{fallback.upper()}"
    first = accepted(path, {}, defaults)
    explicit = f"{identifier.upper()}|{fallback.upper()}|{identifier.upper()}"
    assert accepted(path + "?other=" + fallback.upper(), {"fallback": identifier}, explicit) == first + 1
    for uri, headers in [
        ("/ids/" + identifier.upper(), {}),
        ("/ids/" + identifier.replace("-", ""), {}),
        ("/ids/" + "a" * 36, {}),
        (path + "?other=" + fallback, {}),
        (path + "?other=ABCD", {}),
        (path + "?other=1-2-3-4-5", {}),
        (path, {"fallback": fallback.upper()}),
        (path, {"fallback": "abcd"}),
    ]:
        status, _, body = get(uri, headers)
        assert status == 400, (uri, headers, status, body)
    assert accepted(path, {}, defaults) == first + 2, "rejected UUIDs reached the delegate"


def check_feeds(get):
    for path, expected in [
        ("/stock/counts", [{"count": 7}, {"count": 12}]),
        ("/orders/changes", [{"kind": "order.placed", "orderId": 19, "quantity": 4},
                             {"kind": "order.cancelled", "orderId": 19, "reason": "duplicate\n発送"}]),
        ("/stock/revisions", [{"revision": "before"}, {"revision": "after"}]),
        ("/events?subscriberId=wire", [{"projectId": "wire"}, {"projectId": "cursor-9"}]),
    ]:
        status, headers, body = get(path, {"Accept": "text/event-stream", "Last-Event-ID": "cursor-9"})
        assert status == 200 and headers["content-type"].split(";")[0] == "text/event-stream", (path, status, headers)
        frames = body.decode().replace("\r\n", "\n").split("\n\n")
        assert frames.pop() == "", (path, frames)
        data = [json.loads("\n".join(line[5:].lstrip(" ") for line in frame.splitlines() if line.startswith("data:")))
                for frame in frames]
        assert data == expected, (path, data)
    for path, expected in [("/events", 400), ("/internal/audit", 404), ("/broker/events", 404)]:
        assert get(path, {})[0] == expected, path


def check_metadata(get):
    def records(cursor=None):
        headers = {"Accept": "text/event-stream"}
        if cursor is not None:
            headers["Last-Event-ID"] = cursor
        status, headers, body = get("/behavior/resume", headers)
        assert status == 200 and headers["content-type"].split(";")[0] == "text/event-stream"
        frames = body.decode().replace("\r\n", "\n").split("\n\n")
        assert frames.pop() == ""
        return [dict((name, value.removeprefix(" ")) for name, _, value in
                     (line.partition(":") for line in frame.splitlines())) for frame in frames]
    heartbeat, first = records()
    assert heartbeat == {"": "waiting"}, heartbeat
    assert first["id"] == "cursor/1" and first["retry"] == "1200" and "data" in first, first
    resumed, = records(first["id"])
    assert resumed["id"] == "" and resumed["retry"] == "0" and "data" in resumed, resumed


def check_sessions(address, get):
    for key in ["client-stop", "server-stop"]:
        path = "/behavior/session/" + key
        with closing(http.client.HTTPConnection(address.hostname, address.port, timeout=4)) as c:
            c.request("GET", path, headers={"Accept": "text/event-stream"})
            with closing(c.getresponse()) as response:
                assert response.status == 200
                # A complete first record must arrive while the producer is still waiting.
                frame = []
                while True:
                    line = response.readline()
                    assert line, "EOF before the first SSE record"
                    if line in (b"\n", b"\r\n"):
                        break
                    frame.append(line.strip())
                assert any(line.startswith(b"data:") and b"ready" in line for line in frame), frame
                assert json.loads(get(path + "/active", {})[2]) is True
                if key == "server-stop":
                    with closing(http.client.HTTPConnection(address.hostname, address.port, timeout=4)) as control:
                        control.request("DELETE", path)
                        assert control.getresponse().status == 204
                    assert response.read() == b"", "server must finish the idle stream"
        deadline = time.monotonic() + 4
        while json.loads(get(path + "/active", {})[2]):
            assert time.monotonic() < deadline, (key, "producer still active")
            time.sleep(0.01)


def check_policies(get, native_errors):
    def request(path, status, method="GET"):
        actual, headers, body = get("/behavior/" + path, {}, method)
        assert actual == status, (path, actual, body)
        if status == 200:
            return json.loads(body)
        if path.startswith("retry/exhaust"):
            assert json.loads(body)["detail"] == "attempt 3", body
        if not native_errors and status != 400:
            assert headers["content-type"].split(";")[0] == "application/problem+json", (path, headers)
            assert json.loads(body)["status"] == status, (path, body)
            if path.startswith(("timeout/", "limited", "breaker/probe")):
                problem = json.loads(body)
                title, detail = {
                    429: ("Too Many Requests", "The operation exceeded its server rate limit."),
                    503: ("Service Unavailable", "The operation's circuit breaker is open."),
                    504: ("Gateway Timeout", "The operation exceeded its server timeout."),
                }[status]
                assert (problem["type"], problem["title"], problem["detail"]) == ("about:blank", title, detail)
            if status == 429:
                assert int(headers["retry-after"]) >= 1
    request("retry/invalid", 400)
    assert request("calls/invalid", 200) == 0
    for scenario, status, calls in [("recover", 200, 3), ("exhaust", 503, 3), ("abort", 403, 1),
                                    ("timeout", 200, 2), ("fast", 200, 1)]:
        request(f"retry/{scenario}?scenario={scenario}", status)
        assert request("calls/" + scenario, 200) == calls
    request("limited-retry/quota", 500 if native_errors else 429)
    assert request("calls/quota", 200) == 1
    request("timeout/slow?scenario=slow", 500 if native_errors else 504)
    deadline = time.monotonic() + 3
    while request("calls/cancelled", 200) != 1:
        assert time.monotonic() < deadline, "timeout left the delegate running"
        time.sleep(0.01)
    assert request("timeout/quick?scenario=fast", 200) == 1
    assert request("limited/first", 200) == 1
    assert request("limited/another", 200) == 1
    request("limited/second", 500 if native_errors else 429)
    assert request("calls/second", 200) == 0
    assert request("limited/fresh", 200, "POST") == 1
    request("limited/fresh", 500 if native_errors else 429, "POST")
    assert request("calls/fresh", 200) == 1
    assert request("limited/disabled", 200, "PUT") == 1
    for scenario, status in [("fail", 503), ("skip", 403), ("fail", 503), ("ok", 200), ("fail", 503), ("fail", 503)]:
        request("breaker/trip?scenario=" + scenario, status)
    assert request("calls/trip", 200) == 6
    request("breaker/probe?scenario=ok", 500 if native_errors else 503)
    assert request("calls/probe", 200) == 0
    assert request("breaker/independent", 200, "POST") == 1
    time.sleep(1.1)
    for call in range(1, 4):
        assert request("breaker/probe?scenario=ok", 200) == call
    assert request("limited/second", 200) == 1
    if not native_errors:
        # SmallRye 6.11.2 cannot recover a single-permit rolling window.
        assert request("limited/fresh", 200, "POST") == 2


def check_downloads(address):
    def connect():
        return http.client.HTTPConnection(address.hostname, address.port, timeout=5)

    def request(method, path, token=None, headers=None):
        with closing(connect()) as c:
            c.request(method, path, headers={**(headers or {}), **({"Authorization": "Bearer " + token} if token else {})})
            response = c.getresponse()
            return response.status, response.read()

    def activity(key, token="reader"):
        status, body = request("GET", f"/protected-downloads/{key}/activity", token)
        assert status == 200, (status, body)
        return json.loads(body)

    for token, status in [(None, 401), ("writer", 403)]:
        assert request("GET", "/protected-downloads/rejected?scenario=ok", token)[0] == status
        rejected = activity("rejected")
        assert (rejected["attempts"], rejected["opened"], rejected["active"]) == (0, 0, 0)
    assert request("GET", "/downloads/negotiation", headers={"Accept": "text/plain"})[0] == 406
    assert json.loads(request("GET", "/downloads/negotiation/state")[1]) == "unopened"

    for key in ["complete", "cancel"]:
        path = "/downloads/" + key
        with closing(connect()) as conn:
            conn.request("GET", path)
            with closing(conn.getresponse()) as response:
                assert response.status == 200 and response.read(3) == bytes([0, 255, 128])
                assert json.loads(request("GET", path + "/state")[1]) == "waiting"
                if key == "complete":
                    assert request("PUT", path)[0] == 204
                    assert response.read() == bytes([13, 10, 254])
        deadline = time.monotonic() + 5
        while json.loads(request("GET", path + "/state")[1]) != ("completed" if key == "complete" else "cancelled"):
            assert time.monotonic() < deadline, key
            time.sleep(0.01)

    def open_download(key, token, scenario):
        c = connect()
        c.request("GET", f"/protected-downloads/{key}?scenario={scenario}", headers={"Authorization": "Bearer " + token})
        response = c.getresponse()
        assert response.status == 200
        return c, response

    def closed(key, outcome, attempts):
        deadline = time.monotonic() + 5
        while True:
            state = activity(key)
            if state["active"] == 0 and state["outcome"] == outcome:
                assert state["opened"] == 1 and state["attempts"] == attempts, state
                return
            assert time.monotonic() < deadline, (key, state)
            time.sleep(0.01)

    with ExitStack() as stack:
        streams = []
        for key, token, scenario in [("north", "reader", "retry-before"), ("south", "other-reader", "ok")]:
            conn, response = open_download(key, token, scenario)
            stack.callback(conn.close)
            stack.callback(response.close)
            assert response.read(2) == key[:2].encode()
            assert activity(key)["active"] == 1
            streams.append((key, token, response))
        for key, token, response in reversed(streams):
            assert request("PUT", "/protected-downloads/" + key, token)[0] == 204
            assert response.read() == key[2:].encode()
            closed(key, "completed", 2 if key == "north" else 1)
    for key, scenario, outcome in [("abort", "ok", "cancelled"), ("broken", "fail-after", "failed")]:
        conn, response = open_download(key, "reader", scenario)
        with closing(conn), closing(response):
            assert response.read(2) == b"no"
            if scenario == "fail-after":
                assert request("PUT", "/protected-downloads/" + key, "reader")[0] == 204
                try:
                    response.read()
                except http.client.IncompleteRead as error:
                    assert not error.partial
                else:
                    raise AssertionError("short fixed-length response completed")
        closed(key, outcome, 1)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("url")
    parser.add_argument("suite", choices=["uuids", "feeds", "policies", "transfer", "metadata"])
    parser.add_argument("--quarkus", action="store_true")
    args = parser.parse_args()
    address = urlsplit(args.url)

    def get(path, headers, method="GET"):
        with closing(http.client.HTTPConnection(address.hostname, address.port, timeout=6)) as client:
            client.request(method, path, headers=headers)
            response = client.getresponse()
            return response.status, {k.lower(): v for k, v in response.getheaders()}, response.read()

    if args.suite == "uuids":
        check_uuids(get)
    elif args.suite == "feeds":
        check_feeds(get)
        check_sessions(address, get)
    elif args.suite == "metadata":
        check_metadata(get)
    elif args.suite == "policies":
        check_policies(get, args.quarkus)
    else:
        if not args.quarkus:
            check_downloads(address)
        from upload import verify
        verify(args.url)


if __name__ == "__main__":
    main()
