import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import SundayHummingbird
import Testing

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
