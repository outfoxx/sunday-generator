"""Run the shared HTTP/SSE assertions against the generated aggregate Litestar router."""
import asyncio
import socket
import subprocess
import sys

from litestar import Litestar
from behavior_api.api_server import create_behavior_router
from behavior_api.models import ItemCount, OrderCancelled, OrderPlaced, ProjectEvent, StockRevision


class Feeds:
    async def watch_order_changes(self):
        yield OrderPlaced(kind="order.placed", orderId=19, quantity=4)
        yield OrderCancelled(kind="order.cancelled", orderId=19, reason="duplicate\n発送")

    async def watch_item_counts(self):
        for count in (7, 12):
            yield ItemCount(count=count)

    async def watch_revisions(self):
        for revision in ("before", "after"):
            yield StockRevision(revision=revision)

    async def stream_project_events(self, subscriber_id, last_event_id=None):
        for value in (subscriber_id, last_event_id):
            yield ProjectEvent(project_id=value)


class Sessions:
    def __init__(self):
        self.sessions = {}

    async def subscribe(self, key):
        stop = self.sessions[key] = asyncio.Event()
        try:
            yield "ready"
            await stop.wait()
        finally:
            del self.sessions[key]

    async def stop(self, key):
        self.sessions[key].set()

    async def active(self, key):
        return key in self.sessions


feeds = Feeds()
app = Litestar([create_behavior_router(counts=feeds, revisions=feeds, events=feeds, orders=feeds, sessions=Sessions())])


def verify():
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 0))
        listener.listen()
        port = listener.getsockname()[1]
        server = subprocess.Popen(
            [sys.executable, "-m", "uvicorn", "feeds_litestar:app", "--app-dir", "src", "--fd", str(listener.fileno())],
            pass_fds=(listener.fileno(),),
        )
        try:
            subprocess.run([sys.executable, "wire.py", f"http://127.0.0.1:{port}", "feeds"], check=True, timeout=30)
        finally:
            server.terminate()
            try:
                server.wait(timeout=5)
            except subprocess.TimeoutExpired:
                server.kill()
                server.wait()
