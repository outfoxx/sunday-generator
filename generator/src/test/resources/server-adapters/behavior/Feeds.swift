import Hummingbird
import SundayGenTest
import Testing

/// Serves the standalone and composed HTTP subscriptions on the fixture listener.
private struct AsyncAPIFeeds: CountsAPIDelegate, RevisionsAPIDelegate, EventsAPIDelegate, OrdersAPIDelegate {
  static func register(on router: Router<BasicRequestContext>) {
    let feeds = Self()
    OrdersAPI.register(on: router, delegate: feeds)
    CountsAPI.register(on: router, delegate: feeds)
    RevisionsAPI.register(on: router, delegate: feeds)
    EventsAPI.register(on: router, delegate: feeds)
  }

  func watchOrderChanges() -> AsyncThrowingStream<OrdersAPI.WatchOrderChangesEvent, any Error> {
    events([.orderPlaced(OrderPlaced(orderId: 19, quantity: 4)),
            .orderCancelled(OrderCancelled(orderId: 19, reason: "duplicate\n発送"))])
  }

  func watchItemCounts() -> AsyncThrowingStream<ItemCount, any Error> {
    events([ItemCount(count: 7), ItemCount(count: 12)])
  }

  func watchRevisions() -> AsyncThrowingStream<StockRevision, any Error> {
    events([StockRevision(revision: "before"), StockRevision(revision: "after")])
  }

  func streamProjectEvents(subscriberId: String, lastEventID: String?) -> AsyncThrowingStream<ProjectEvent, any Error> {
    events([ProjectEvent(projectId: subscriberId), ProjectEvent(projectId: lastEventID ?? "initial")])
  }

  private func events<Event: Sendable>(_ values: [Event]) -> AsyncThrowingStream<Event, any Error> {
    AsyncThrowingStream { continuation in
      for value in values { continuation.yield(value) }
      continuation.finish()
    }
  }
}

@Test func sharedFeeds() async throws {
  let router = Router()
  AsyncAPIFeeds.register(on: router)
  SessionsAPI.register(on: router, delegate: Sessions())
  try await checkWire(router, suite: "feeds")
}

private actor Sessions: SessionsAPIDelegate {
  typealias Output = AsyncThrowingStream<String, any Error>
  private var sessions: [String: Output.Continuation] = [:]

  func subscribe(key: String) -> Output {
    let (stream, continuation) = Output.makeStream()
    sessions[key] = continuation
    continuation.onTermination = { _ in Task { await self.release(key) } }
    continuation.yield("ready")
    return stream
  }

  func stop(key: String) { sessions[key]?.finish() }
  func active(key: String) -> Bool { sessions[key] != nil }
  private func release(_ key: String) { sessions[key] = nil }
}
