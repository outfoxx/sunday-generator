#if os(macOS)
  import Foundation
  import OrdersClient
  import Sunday
  import Testing

  @Test func generatedClientDetectsServerCancellation() async throws {
    try await withOrdersServer { baseURL in
      try await withThrowingTaskGroup(of: Void.self) { group in
        group.addTask { try await measureServerCancellation(baseURL: baseURL) }
        group.addTask {
          try await Task.sleep(for: .seconds(10))
          throw StreamFailure.timedOut
        }
        defer { group.cancelAll() }
        try await group.next()
      }
    }
  }

  private func measureServerCancellation(baseURL: String) async throws {
    let connections = ConnectionLog()
    let transport = URLSessionTransport(baseURL: Sunday.URI.Template(format: baseURL), requestAdapter: connections)
    defer { transport.close() }
    let client = OrdersClient.API(transport: transport)
    let id = UUID().uuidString
    var events = client.subscribeOrders(subscriptionId: id).makeAsyncIterator()
    try #require(try await events.next()?.quantity == 2)

    let tasks = await transport.eventSession.allTasks
    try #require(tasks.count == 1)
    let task = tasks[0]
    try #require(task.state == .running && task.originalRequest?.url?.lastPathComponent == id)
    let (completion, timestamp) = AsyncStream<ContinuousClock.Instant>.makeStream()
    let observation = task.observe(\.state) { task, _ in
      if task.state == .completed {
        timestamp.yield(.now)
        timestamp.finish()
      }
    }
    defer { observation.invalidate() }

    let activity = try await client.cancelOrderSubscription(subscriptionId: id).execute()
    let acknowledged = ContinuousClock.now
    try #require(activity.opened == 1 && activity.active == 0 && activity.produced == 1)
    let completed = try #require(await completion.first { _ in true })
    try #require(task.error == nil)

    try #require(try await events.next()?.quantity == 4)
    let attempts = await connections.attempts
    try #require(attempts.map(\.method) == ["GET", "DELETE", "GET"])

    // The server cancelled between DELETE dispatch and acknowledgement. These bounds
    // use a single clock even when the listener runs in another OS.
    let lower = max(.zero, acknowledged.duration(to: completed))
    let upper = attempts[1].time.duration(to: completed)
    let reconnect = completed.duration(to: attempts[2].time)
    #expect(lower <= upper && upper < .milliseconds(1200))
    // URLSession's completion observer and Sunday's EOF reader are scheduled independently.
    #expect(reconnect >= .milliseconds(1190))
    print(String(format: "SSE server cancellation: disconnect [%.3f, %.3f] ms; reconnect %.3f ms (retry 1200 ms)",
                 milliseconds(lower), milliseconds(upper), milliseconds(reconnect)))
  }

  private func milliseconds(_ duration: Duration) -> Double {
    let parts = duration.components
    return Double(parts.seconds) * 1000 + Double(parts.attoseconds) / 1e15
  }
#endif
