import Hummingbird
import OrdersModels
import OrdersServer

/// Serves the standalone and composed HTTP subscriptions on the fixture listener.
package struct AsyncAPIFeeds: CountsStreamAPIDelegate, RevisionsStreamAPIDelegate, EventsStreamAPIDelegate {
  package static func register(on router: Router<BasicRequestContext>) {
    let feeds = Self()
    CountsStreamAPI.register(on: router, delegate: feeds)
    RevisionsStreamAPI.register(on: router, delegate: feeds)
    EventsStreamAPI.register(on: router, delegate: feeds)
  }

  package func watchItemCounts() -> AsyncThrowingStream<ItemCount, any Error> {
    events([ItemCount(count: 7), ItemCount(count: 12)])
  }

  package func watchRevisions() -> AsyncThrowingStream<StockRevision, any Error> {
    events([StockRevision(revision: "before"), StockRevision(revision: "after")])
  }

  package func streamProjectEvents(subscriberId: String, lastEventID: String?) -> AsyncThrowingStream<ProjectEvent, any Error> {
    events([ProjectEvent(projectId: subscriberId), ProjectEvent(projectId: lastEventID ?? "initial")])
  }

  private func events<Event: Sendable>(_ values: [Event]) -> AsyncThrowingStream<Event, any Error> {
    AsyncThrowingStream { continuation in
      for value in values { continuation.yield(value) }
      continuation.finish()
    }
  }
}
