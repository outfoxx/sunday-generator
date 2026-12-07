import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import Testing

@Test func finiteOrderEventStream() async throws {
  let router = Router()
  OrdersServer.API.register(on: router, delegate: Orders())
  try await Application(router: router).test(.live) { client in
    let response = try await client.execute(uri: "/orders/events?limit=3", method: .get)
    #expect(response.status == .ok)
    #expect(response.headers[.contentType] == "text/event-stream")
    let body = String(decoding: response.body.readableBytesView, as: UTF8.self)
    let records = body.components(separatedBy: "\n\n")
    #expect(records.last == "")
    let orders = try records.dropLast().map { record in
      let lines = record.components(separatedBy: "\n")
      try #require(lines.allSatisfy { $0.hasPrefix("data: ") })
      let json = lines.map { $0.dropFirst(6) }.joined(separator: "\n")
      return try JSONDecoder().decode(Order.self, from: Data(json.utf8))
    }
    #expect(orders.map(\.quantity) == [2, 4, 6])
    #expect(orders.map(\.note) == ["order 1\n発送", "order 2\n発送", "order 3\n発送"])
  }
}

@Test func namedOrderEventsOnTheWire() async throws {
  let router = Router()
  OrdersServer.API.register(on: router, delegate: Orders())
  try await Application(router: router).test(.live) { client in
    let response = try await client.execute(uri: "/orders/changes", method: .get)
    #expect(response.status == .ok)
    #expect(response.headers[.contentType] == "text/event-stream")
    let records = String(decoding: response.body.readableBytesView, as: UTF8.self).components(separatedBy: "\n\n")
    try #require(records.count == 5 && records[4].isEmpty)
    #expect(records[0].hasPrefix("id: placed-19\nevent: order.placed\ndata: "))
    #expect(records[1] == ": still here")
    #expect(records[2] == "retry: 750")
    #expect(records[3].hasPrefix("event: order.cancelled\ndata: "))
  }
}

@Test func resumeMetadataOnTheWire() async throws {
  let router = Router()
  OrdersServer.API.register(on: router, delegate: Orders())
  // Each resume attempt opens a fresh HTTP/1 connection to the live listener.
  try await Application(router: router).test(.ahc(.http)) { client in
    let header = try #require(HTTPFields.Element.Name("Last-Event-ID"))
    let first = try await client.execute(uri: "/orders/resumable", method: .get, headers: [.connection: "close", header: "start"])
    #expect(first.status == .ok)
    #expect(first.headers[.contentType] == "text/event-stream")
    let records = String(decoding: first.body.readableBytesView, as: UTF8.self).components(separatedBy: "\n\n")
    try #require(records.count == 4 && records[3].isEmpty)
    #expect(records[0] == ": ready\n: id: ignored\n: retry: 0")
    #expect(records[1].hasPrefix("id: orders/19:1\nretry: 1200\ndata: "))
    #expect(records[2] == ": waiting")

    let resumed = try await client.execute(uri: "/orders/resumable", method: .get, headers: [.connection: "close", header: "orders/19:1"])
    let body = String(decoding: resumed.body.readableBytesView, as: UTF8.self)
    #expect(body.hasPrefix("id: \nretry: 0\ndata: "))
    #expect(body.hasSuffix("\n\n"))
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientStreamsOrders() async throws {
    try await withOrdersServer(verifyStream)
  }

  @Test func generatedClientDecodesNamedOrderEvents() async throws {
    try await withOrdersServer { baseURL in
      let transport = URLSessionTransport(baseURL: Sunday.URI.Template(format: baseURL))
      defer { transport.close() }
      try await withThrowingTaskGroup(of: Void.self) { group in
        group.addTask {
          let client = OrdersClient.API(transport: transport)
          var events = client.watchOrderChanges().makeAsyncIterator()
          let first = try await events.next()
          let placed = try #require(first as? OrdersModels.OrderPlaced)
          #expect(placed.orderId == 19)
          #expect(placed.quantity == 4)
          #expect(placed.id == placed.orderId)
          let second = try await events.next()
          let cancelled = try #require(second as? OrdersModels.OrderCancelled)
          #expect(cancelled.orderId == placed.orderId)
          #expect(cancelled.reason == "duplicate")
          #expect(cancelled.id == cancelled.orderId)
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

  actor ConnectionLog: RequestAdapter {
    var attempts: [(method: String?, id: String?, time: ContinuousClock.Instant)] = []

    func adapt(request: URLRequest) async throws -> URLRequest {
      attempts.append((request.httpMethod, request.value(forHTTPHeaderField: "Last-Event-ID"), .now))
      return request
    }
  }

  @Test func generatedClientResumesWithEventMetadata() async throws {
    try await withOrdersServer { baseURL in
      let connections = ConnectionLog()
      let transport = URLSessionTransport(baseURL: Sunday.URI.Template(format: baseURL), requestAdapter: connections)
      defer { transport.close() }
      try await withThrowingTaskGroup(of: Void.self) { group in
        group.addTask {
          let client = OrdersClient.API(transport: transport)
          var events = client.resumeOrders(lastEventID: "start").makeAsyncIterator()
          for expected in ["first", "resumed", "cursor cleared"] {
            let order = try await events.next()
            #expect(order?.note == expected)
          }
          let attempts = await connections.attempts
          try #require(attempts.count >= 3)
          #expect(attempts.prefix(3).map(\.id) == ["start", "orders/19:1", nil])
          #expect(attempts[0].time.duration(to: attempts[1].time) >= .milliseconds(1200))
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

  @Test func generatedClientCancelsOrderSubscription() async throws {
    try await withOrdersServer { baseURL in
      let transport = URLSessionTransport(baseURL: Sunday.URI.Template(format: baseURL))
      defer { transport.close() }
      let client = OrdersClient.API(transport: transport)
      let id = UUID().uuidString
      let stream = client.subscribeOrders(subscriptionId: id)
      // Keep the stream and transport alive throughout the server-side cleanup checks.
      defer { withExtendedLifetime(stream) {} }

      try await withThrowingTaskGroup(of: Void.self) { group in
        group.addTask {
          let (received, delivery) = AsyncThrowingStream<Int, any Error>.makeStream()
          let consumer = Task {
            do {
              for try await order in stream { delivery.yield(order.quantity) }
              delivery.finish()
            } catch {
              delivery.finish(throwing: error)
            }
          }
          defer { consumer.cancel() }
          var events = received.makeAsyncIterator()
          try #require(try await events.next() == 2)
          let before = try await client.getSubscriptionActivity(subscriptionId: id).execute()
          #expect(before.opened == 1 && before.active == 1 && before.produced == 1)
          try await client.publishOrderUpdate(subscriptionId: id).execute()
          try #require(try await events.next() == 4)
          consumer.cancel()
          do {
            #expect(try await events.next() == nil)
          } catch is CancellationError {}
        }
        group.addTask {
          try await Task.sleep(for: .seconds(10))
          throw StreamFailure.timedOut
        }
        defer { group.cancelAll() }
        try await group.next()
      }

      // No further event is published while the delegate is waiting for an update.
      let deadline = ContinuousClock.now.advanced(by: .seconds(5))
      while try await client.getSubscriptionActivity(subscriptionId: id).execute().active != 0 {
        guard ContinuousClock.now < deadline else { throw StreamFailure.subscriptionStillActive }
        try await Task.sleep(for: .milliseconds(20))
      }
      try await client.publishOrderUpdate(subscriptionId: id).execute()
      let after = try await client.getSubscriptionActivity(subscriptionId: id).execute()
      #expect(after.opened == 1 && after.active == 0 && after.produced == 2)
    }
  }

  func withOrdersServer(raw: Bool = false, _ verify: @Sendable (String) async throws -> Void) async throws {
    let variable = raw ? "SUNDAY_RAW_ORDERS_TEST_URL" : "SUNDAY_ORDERS_TEST_URL"
    if let url = ProcessInfo.processInfo.environment[variable] {
      try await verify(url)
    } else {
      let router = Router()
      if raw {
        OrdersServer.RawAPI.register(on: router, delegate: RawOrders())
      } else {
        OrdersServer.API.register(on: router, delegate: Orders())
        AsyncAPIFeeds.register(on: router)
      }
      try await Application(router: router).test(.ahc(.http)) { listener in
        let port = try #require(listener.port)
        try await verify("http://localhost:\(port)")
      }
    }
  }

  enum StreamFailure: Error { case timedOut, endedEarly, subscriptionStillActive }

  private func verifyStream(baseURL: String) async throws {
    let transport = URLSessionTransport(baseURL: Sunday.URI.Template(format: baseURL))
    defer { transport.close() }
    try await withThrowingTaskGroup(of: [Order].self) { group in
      group.addTask {
        let client = OrdersClient.API(transport: transport)
        var received: [OrdersModels.Order] = []
        // No limit keeps the response open, so a buffering client cannot pass.
        for try await order in client.watchOrders(limit: nil) {
          received.append(order)
          if received.count == 3 { return received }
        }
        throw StreamFailure.endedEarly
      }
      group.addTask {
        try await Task.sleep(for: .seconds(10))
        throw StreamFailure.timedOut
      }
      defer { group.cancelAll() }
      let received = try await group.next()
      #expect(received?.map(\.quantity) == [2, 4, 6])
      #expect(received?.map(\.note) == ["order 1\n発送", "order 2\n発送", "order 3\n発送"])
    }
  }
#endif
