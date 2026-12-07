"""Exercise HTTP/1 upload framing and disconnects against the generated OrdersListener."""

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
    print(f"Passed {base_url}: declared and chunked 413, exact-limit upload, unread tail, disconnect cleanup")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base_url")
    verify(parser.parse_args().base_url)
