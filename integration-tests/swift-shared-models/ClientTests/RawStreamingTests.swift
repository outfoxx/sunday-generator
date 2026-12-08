import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import Testing

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientDecodesRawOrderEvents() async throws {
    try await withOrdersServer(raw: true) { baseURL in
      let connections = ConnectionLog()
      let transport = URLSessionTransport(baseURL: Sunday.URI.Template(format: baseURL), requestAdapter: connections)
      defer { transport.close() }
      try await withThrowingTaskGroup(of: Void.self) { group in
        group.addTask {
          let client = OrdersClient.API(transport: transport)
          var events = client.watchOrderChanges().makeAsyncIterator()
          let placed = try #require(try await events.next() as? OrderPlaced)
          #expect(placed.orderId == 19 && placed.quantity == 4)
          let cancelled = try #require(try await events.next() as? OrderCancelled)
          #expect(cancelled.orderId == placed.orderId && cancelled.reason == "🚦 fermé")
          let replayed = try #require(try await events.next() as? OrderPlaced)
          #expect(replayed.orderId == placed.orderId)
          let attempts = await connections.attempts
          try #require(attempts.map(\.id) == [nil, "raw/2"])
          #expect(attempts[0].time.duration(to: attempts[1].time) >= .milliseconds(750))
        }
        group.addTask {
          try await Task.sleep(for: .seconds(10))
          throw StreamFailure.timedOut
        }
        defer { group.cancelAll() }
        try await group.next()
      }
    }
  }
#endif
