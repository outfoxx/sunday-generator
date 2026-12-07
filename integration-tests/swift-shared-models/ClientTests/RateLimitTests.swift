import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import SundayHummingbird
import Testing

// Each router gets its own connection object backed by the same admission authority.
private struct StoreConnection: SundayRateLimitStore {
  let authority: SharedAuthority
  func acquire(for key: SundayRateLimit.Key, policy: SundayRateLimit) async throws -> SundayRateLimit.Decision {
    try await authority.acquire(key, policy: policy)
  }
}

private actor SharedAuthority {
  private var seen = Set<SundayRateLimit.Key>()
  private var offline = false

  func disconnect() { offline = true }

  func acquire(_ key: SundayRateLimit.Key, policy: SundayRateLimit) throws -> SundayRateLimit.Decision {
    struct Disconnected: Error {}
    if offline { throw Disconnected() }
    #expect(key.api == "orders" && key.path == "/limited-orders/{attemptId}")
    #expect(policy == SundayRateLimit(value: 1, window: .seconds(1), type: .rolling))
    return seen.insert(key).inserted ? .allowed : .denied(retryAfter: .milliseconds(1201))
  }
}

@Test func independentlyRegisteredRoutesShareAdmission() async throws {
  let authority = SharedAuthority()
  let first = Router(), second = Router()
  let firstOrders = Orders(), secondOrders = Orders()
  OrdersServer.API.register(on: first, delegate: firstOrders, rateLimitStore: StoreConnection(authority: authority))
  OrdersServer.API.register(on: second, delegate: secondOrders, rateLimitStore: StoreConnection(authority: authority))

  try await Application(router: first).test(.live) { client in
    let admitted = try await client.execute(uri: "/limited-orders/one?busy=false", method: .get)
    #expect(admitted.status == .ok)
    #expect(await firstOrders.readLimitedOrderCalls(attemptId: "one") == 1)
  }
  try await Application(router: second).test(.live) { client in
    let path = "/limited-orders/two"
    let denied = try await client.execute(uri: path + "?busy=false", method: .get)
    #expect(denied.status == .tooManyRequests)
    #expect(denied.headers[.retryAfter] == "2")
    #expect(denied.headers[.contentType] == "application/problem+json")
    let problem = try JSONSerialization.jsonObject(with: Data(denied.body.readableBytesView)) as? [String: Any]
    #expect(problem?["status"] as? Int == 429 && problem?["type"] as? String == "about:blank")
    #expect(await secondOrders.readLimitedOrderCalls(attemptId: "two") == 0)

    let independent = try await client.execute(uri: path, method: .post)
    #expect(independent.status == .ok)
    await authority.disconnect()
    let unavailable = try await client.execute(uri: path, method: .post)
    #expect(unavailable.status == .serviceUnavailable)
    #expect(unavailable.headers[.retryAfter] == nil)
    let disabled = try await client.execute(uri: path, method: .put)
    #expect(disabled.status == .ok)
    #expect(await secondOrders.readLimitedOrderCalls(attemptId: "two") == 1)
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientReceivesRateLimit() async throws {
    if let url = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
      try await verifyRateLimit(at: url)
    } else {
      let router = Router()
      OrdersServer.API.register(on: router, delegate: Orders())
      try await Application(router: router).test(.ahc(.http)) { listener in
        let port = try #require(listener.port)
        try await verifyRateLimit(at: "http://localhost:\(port)")
      }
    }
  }

  private func verifyRateLimit(at url: String) async throws {
    let transport = URLSessionTransport(baseURL: .init(format: url))
    defer { transport.close() }
    let client = OrdersClient.API(transport: transport)
    let id = UUID().uuidString
    do {
      _ = try await client.limitedOrder(attemptId: id, busy: true).execute()
      Issue.record("Expected the retried attempt to exhaust the GET quota")
    } catch let problem as GenericProblem {
      #expect(problem.status == 429 && problem.title == "Too Many Requests")
      #expect(problem.detail == "The operation exceeded its server rate limit.")
    }
    #expect(try await client.readLimitedOrderCalls(attemptId: id).execute() == 1)
    let submitted = try await client.submitLimitedOrder(attemptId: id).execute()
    #expect(submitted.quantity == 8)
    try await Task.sleep(for: .seconds(1))
    let recovered = try await client.limitedOrder(attemptId: id, busy: false).execute()
    #expect(recovered.quantity == 4)
    #expect(try await client.readLimitedOrderCalls(attemptId: id).execute() == 3)
  }
#endif
