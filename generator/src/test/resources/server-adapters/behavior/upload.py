"""Exercise HTTP/1 upload framing and disconnects against a generated server."""

import argparse
import http.client
import json
import time
import uuid
from contextlib import closing
from urllib.parse import urlsplit


def verify(base_url):
    address = urlsplit(base_url)
    limit = 2 * 1024 * 1024  # BasicRequestContext.maxUploadSize

    def connection():
        return http.client.HTTPConnection(address.hostname, address.port, timeout=5)

    def path(key, scenario=None):
        route = f"/stream-uploads/{key}"
        return route if scenario is None else f"{route}?scenario={scenario}"

    def progress(key):
        with closing(connection()) as client:
            client.request("GET", path(key))
            response = client.getresponse()
            assert response.status == 200, response.status
            return json.load(response)

    def wait_for(key, predicate):
        deadline = time.monotonic() + 5
        while True:
            state = progress(key)
            if predicate(state):
                return state
            if time.monotonic() >= deadline:
                raise AssertionError(f"Timed out waiting for upload {key}: {state}")
            time.sleep(0.01)

    key = uuid.uuid4().hex
    with closing(connection()) as client:
        client.request("POST", path(key, "ok"), b"wrong type", {"Content-Type": "text/plain"})
        assert (response := client.getresponse()).status == 415, response.status
    assert progress(key)["attempts"] == 0

    key = uuid.uuid4().hex
    with closing(connection()) as client:
        client.putrequest("POST", path(key, "ok"))
        client.putheader("Content-Type", "application/octet-stream")
        client.putheader("Transfer-Encoding", "chunked")
        client.endheaders()
        client.send(b"2\r\n\x00\xff\r\n")
        assert wait_for(key, lambda state: state["bytesRead"] == 2)["active"] == 1
        client.send(b"2\r\n\x80\n\r\n0\r\n\r\n")
        response = client.getresponse()
        assert response.status == 200
        receipt = json.load(response)
        assert receipt == {"size": 4, "checksum": "d865bb7bf628b7de"}, receipt

    # With a declared size, admission must fail before any delegate code runs.
    key = uuid.uuid4().hex
    with closing(connection()) as client:
        client.putrequest("POST", path(key, "ok"))
        client.putheader("Content-Type", "application/octet-stream")
        client.putheader("Content-Length", str(limit + 1))
        client.endheaders()
        assert (response := client.getresponse()).status == 413, response.status
    assert progress(key)["attempts"] == 0

    # With chunked transfer the limit applies cumulatively, including an unread tail.
    chunk = b"\xff" * 65536
    chunks = [chunk] * (limit // len(chunk))
    for scenario, extra, expected in [("ok", [], 200), ("ok", [b"!"], 413), ("ignore-body", [b"!"], 413)]:
        key = uuid.uuid4().hex
        with closing(connection()) as client:
            client.request("POST", path(key, scenario), iter(chunks + extra),
                           {"Content-Type": "application/octet-stream"}, encode_chunked=True)
            response = client.getresponse()
            assert response.status == expected, (scenario, response.status)
            if expected == 200:
                assert json.load(response)["size"] == limit
        state = progress(key)
        assert state["attempts"] == 1 and state["active"] == 0, state
        assert state["bytesRead"] <= limit, state

    chunk = b"x" * 65536
    # Both framing modes leave the delegate awaiting the next bytes when the socket closes.
    for chunked in (False, True):
        key = uuid.uuid4().hex
        with closing(connection()) as client:
            client.putrequest("POST", path(key, "ok"))
            client.putheader("Content-Type", "application/octet-stream")
            if chunked:
                client.putheader("Transfer-Encoding", "chunked")
                client.endheaders()
                client.send(f"{len(chunk):X}\r\n".encode() + chunk + b"\r\n")
            else:
                client.putheader("Content-Length", str(limit))
                client.endheaders(chunk)
            before = wait_for(key, lambda state: state["bytesRead"] == len(chunk))
            assert before["active"] == 1 and before["attempts"] == 1, before
        after = wait_for(key, lambda state: state["active"] == 0)
        assert after["bytesRead"] == len(chunk) and after["attempts"] == 1, after
    for scenario, expected, attempts in [("retry-before-read", 200, 2), ("fail-after-read", 503, 1)]:
        key = uuid.uuid4().hex
        with closing(connection()) as client:
            client.request("POST", path(key, scenario), b"abcd", {"Content-Type": "application/octet-stream"})
            response = client.getresponse()
            assert response.status == expected, (scenario, response.status, response.read())
            if expected == 200:
                assert json.load(response)["size"] == 4
            else:
                assert json.load(response)["detail"] == "failed after reading"
        state = progress(key)
        assert (state["attempts"], state["bytesRead"], state["active"]) == (attempts, 4, 0), state


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base_url")
    verify(parser.parse_args().base_url)
