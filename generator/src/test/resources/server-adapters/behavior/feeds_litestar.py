"""Run the shared HTTP/SSE assertions against the generated aggregate Litestar router."""
import asyncio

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
