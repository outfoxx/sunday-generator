"""Run the generated Apple client against fresh normal and raw listeners on either OS."""

import argparse
from contextlib import ExitStack, closing
from http.client import HTTPConnection, HTTPException
import os
from pathlib import Path
import socket
import subprocess
import sys
import time

FIXTURE = Path(__file__).resolve().parent
CONSUMER = FIXTURE.parents[2] / "consumer"


def listener(stack, args, raw):
    flags = ["--raw"] if raw else []
    if args.linux_bundle:
        container = subprocess.check_output([
            "docker", "run", "--detach", "--publish", "127.0.0.1::8817",
            "--mount", f"type=bind,source={args.linux_bundle.resolve()},target=/orders,readonly",
            args.image, "/orders/OrdersListener", *flags,
        ], text=True).strip()
        stack.callback(subprocess.run, ["docker", "rm", "-f", container], check=True)
        port = int(subprocess.check_output(["docker", "port", container, "8817/tcp"], text=True).split(":")[-1])
    else:
        with socket.socket() as reservation:
            reservation.bind(("127.0.0.1", 0))
            port = reservation.getsockname()[1]
        binary_dir = subprocess.check_output(["swift", "build", "--show-bin-path"], cwd=CONSUMER, text=True).strip()
        process = subprocess.Popen([Path(binary_dir) / "OrdersListener", *flags],
                                   env={**os.environ, "SUNDAY_ORDERS_PORT": str(port)})
        stack.callback(process.wait, timeout=10)
        stack.callback(process.terminate)

    for _ in range(100):
        if not args.linux_bundle and process.poll() is not None:
            raise RuntimeError(f"OrdersListener exited with {process.returncode}")
        try:
            with closing(HTTPConnection("127.0.0.1", port, timeout=0.5)) as connection:
                connection.request("GET", "/fixture-readiness")
                if connection.getresponse().status == 404:
                    return f"http://127.0.0.1:{port}"
        except (OSError, HTTPException):
            time.sleep(0.1)
    if args.linux_bundle:
        subprocess.run(["docker", "logs", container], check=True)
    raise RuntimeError(f"OrdersListener did not start on port {port}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--linux-bundle", type=Path, help="directory with the Linux listener and SwiftPM resources")
    parser.add_argument("--image", default="swift:6.4.2")
    args = parser.parse_args()
    if sys.platform != "darwin":
        parser.error("The generated Sunday client requires macOS")
    discovered = subprocess.check_output(["swift", "test", "list", "--skip-build"], cwd=CONSUMER, text=True)
    for test in ("generatedClientCallsHummingbird", "generatedClientDecodesRawOrderEvents"):
        if test not in discovered:
            raise RuntimeError(f"Missing generated-client test: {test}")
    with ExitStack() as stack:
        regular = listener(stack, args, False)
        raw = listener(stack, args, True)
        print(f"Testing Orders at {regular} and raw SSE at {raw}", flush=True)
        env = {**os.environ, "SUNDAY_ORDERS_TEST_URL": regular, "SUNDAY_RAW_ORDERS_TEST_URL": raw}
        subprocess.run(["swift", "test", "--force-resolved-versions", "--filter", "generatedClient"],
                       env=env, cwd=CONSUMER, check=True)
        subprocess.run(["python3", FIXTURE / "test-stream-upload.py", regular], check=True)


if __name__ == "__main__":
    main()
