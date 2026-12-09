import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import Testing

@Test func retryExhaustionOnTheWire() async throws {
  let router = Router()
  let orders = Orders()
  OrdersServer.API.register(on: router, delegate: orders)
  try await Application(router: router).test(.live) { client in
    let path = "/retries/wire"
    let invalid = try await client.execute(uri: path, method: .post, headers: [.contentType: "application/json"],
                                           body: .init(string: #"{"quantity":3}"#))
    #expect(invalid.status == .badRequest)
    #expect(await orders.retryAttempts(attemptId: "wire") == 0)
    let response = try await client.execute(uri: path, method: .post, headers: [.contentType: "application/json"],
                                            body: .init(string: #"{"quantity":4,"note":"exhaust"}"#))
    #expect(response.status == .serviceUnavailable)
    #expect(response.headers[.contentType] == "application/problem+json")
    let problem = try JSONDecoder().decode(OrderBusyProblem.self, from: Data(response.body.readableBytesView))
    #expect(problem.detail == "attempt 3")
    #expect(await orders.retryAttempts(attemptId: "wire") == 3)
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientReceivesRetriedOrder() async throws {
    if let url = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
      try await verifyRetries(at: url)
    } else {
      let router = Router()
      OrdersServer.API.register(on: router, delegate: Orders())
      try await Application(router: router).test(.ahc(.http)) { listener in
        let port = try #require(listener.port)
        try await verifyRetries(at: "http://localhost:\(port)")
      }
    }
  }

  private func verifyRetries(at url: String) async throws {
    let transport = URLSessionTransport(baseURL: .init(format: url))
    defer { transport.close() }
    let client = OrdersClient.API(transport: transport)
    for (scenario, attempts) in [("recover", 3), ("exhaust", 3), ("abort", 1), ("timeout", 2), ("fast", 1)] {
      let id = UUID().uuidString
      let order = try OrdersModels.Order(quantity: 8, note: scenario)
      do {
        let response = try await client.retryOrder(attemptId: id, body: order).response()
        #expect(["recover", "timeout", "fast"].contains(scenario))
        #expect(response.statusCode == 200 && response.result.quantity == 8 && response.result.note == scenario)
      } catch let problem as OrderBusyProblem {
        #expect(scenario == "exhaust" && problem.status == 503 && problem.detail == "attempt 3")
      } catch let problem as MissingOrderProblem {
        #expect(scenario == "abort" && problem.status == 404)
      }
      let actual = try await client.retryAttempts(attemptId: id).execute()
      #expect(actual == attempts)
    }
  }
#endif
