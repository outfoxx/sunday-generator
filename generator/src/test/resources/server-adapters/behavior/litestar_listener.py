"""Run shared HTTP probes against a generated Litestar application on an ephemeral port."""
import socket
import subprocess
import sys


def verify(module, suite):
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 0))
        listener.listen()
        port = listener.getsockname()[1]
        server = subprocess.Popen(
            [sys.executable, "-m", "uvicorn", f"{module}:app", "--app-dir", "src", "--fd", str(listener.fileno())],
            pass_fds=(listener.fileno(),),
        )
        try:
            subprocess.run([sys.executable, "wire.py", f"http://127.0.0.1:{port}", suite], check=True, timeout=30)
        finally:
            server.terminate()
            try:
                server.wait(timeout=5)
            except subprocess.TimeoutExpired:
                server.kill()
                server.wait()
