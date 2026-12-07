import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import SundayHummingbird
import Testing

private actor DenyingLimiter: SundayRateLimitStore {
  private(set) var calls = 0
  func acquire(for key: SundayOperationKey, policy: SundayRateLimit) -> SundayRateLimit.Decision {
    calls += 1
    return .denied(retryAfter: .seconds(1))
  }
}

private struct BreakerConnection: SundayCircuitBreakerStore {
  let backend: SundayMemoryCircuitBreakerStore

  func acquire(for key: SundayOperationKey, settings: SundayCircuitBreaker.Settings) async throws -> String? {
    try await backend.acquire(for: key, settings: settings)
  }

  func record(_ outcome: SundayCircuitBreaker.Outcome, for key: SundayOperationKey, ticket: String) async {
    await backend.record(outcome, for: key, ticket: ticket)
  }
}

@Test func generatedRoutersShareBreakerAndCheckItBeforeTheLimiter() async throws {
  let shared = SundayMemoryCircuitBreakerStore()
  let limiter = DenyingLimiter()
  let a = Router(), b = Router()
  let orders = Orders()
  for router in [a, b] {
    OrdersServer.API.register(on: router, delegate: orders, rateLimitStore: limiter,
                              circuitBreakerStore: BreakerConnection(backend: shared))
  }
  try await Application(router: a).test(.live) { client in
    for _ in 0..<2 {
      let response = try await client.execute(uri: "/breaker-orders/one?outcome=ok", method: .get)
      #expect(response.status == .tooManyRequests)
    }
    #expect(await limiter.calls == 4)
  }
  try await Application(router: b).test(.live) { client in
    let response = try await client.execute(uri: "/breaker-orders/two?outcome=ok", method: .get)
    #expect(response.status == .serviceUnavailable)
    #expect(response.headers[.contentType] == "application/problem+json")
    let json = try JSONSerialization.jsonObject(with: Data(response.body.readableBytesView)) as? [String: Any]
    #expect(json?["status"] as? Int == 503 && json?["type"] as? String == "about:blank")
    #expect(json?["title"] as? String == "Service Unavailable")
    #expect(json?["detail"] as? String == "The operation's circuit breaker is open.")
    #expect(await limiter.calls == 4)
    #expect(await orders.breakerCalls(attemptId: "two") == 0)
    let independent = try await client.execute(uri: "/breaker-orders/two", method: .post)
    #expect(independent.status == .ok)
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientObservesBreakerRecovery() async throws {
    if let url = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
      try await verifyRecovery(at: url)
    } else {
      let router = Router()
      OrdersServer.API.register(on: router, delegate: Orders())
      try await Application(router: router).test(.ahc(.http)) { listener in
        let port = try #require(listener.port)
        try await verifyRecovery(at: "http://localhost:\(port)")
      }
    }
  }

  private func verifyRecovery(at url: String) async throws {
    let transport = URLSessionTransport(baseURL: .init(format: url))
    defer { transport.close() }
    let client = OrdersClient.API(transport: transport)
    let id = UUID().uuidString

    // The fourth call fills the window. Eviction brings it to three failures on call six.
    for outcome in ["busy", "missing", "busy", "ok", "busy", "busy"] {
      do {
        let order = try await client.breakerOrder(attemptId: id, outcome: outcome).execute()
        #expect(outcome == "ok" && order.quantity == 4)
      } catch let problem as OrderBusyProblem {
        #expect(outcome == "busy" && problem.status == 503)
      } catch let problem as MissingOrderProblem {
        #expect(outcome == "missing" && problem.status == 404)
      }
    }
    do {
      _ = try await client.breakerOrder(attemptId: id, outcome: "ok").execute()
      Issue.record("Expected an open-circuit Problem")
    } catch let problem as GenericProblem {
      #expect(problem.status == 503 && problem.title == "Service Unavailable")
      #expect(problem.type == "about:blank" && problem.detail == "The operation's circuit breaker is open.")
    }
    #expect(try await client.breakerCalls(attemptId: id).execute() == 6)
    let independent = try await client.independentOrder(attemptId: id).execute()
    #expect(independent.quantity == 8)

    try await Task.sleep(for: .seconds(1))
    for _ in 0..<3 {
      let recovered = try await client.breakerOrder(attemptId: id, outcome: "ok").response()
      #expect(recovered.statusCode == 200 && recovered.result.quantity == 4)
    }
    #expect(try await client.breakerCalls(attemptId: id).execute() == 9)
  }
#endif
