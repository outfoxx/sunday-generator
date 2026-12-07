import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import Testing

@Test func timedOutOrderOnTheWire() async throws {
  let router = Router()
  let orders = Orders()
  OrdersServer.API.register(on: router, delegate: orders)
  try await Application(router: router).test(.live) { client in
    let response = try await client.execute(uri: "/deadlines/wire?slow=true", method: .post)
    #expect(response.status == .gatewayTimeout)
    #expect(response.headers[.contentType] == "application/problem+json")
    let body = try JSONSerialization.jsonObject(with: Data(response.body.readableBytesView))
    let problem = try #require(body as? [String: Any])
    #expect(problem["type"] as? String == "about:blank")
    #expect(problem["title"] as? String == "Gateway Timeout")
    #expect(problem["status"] as? Int == 504)
    #expect(problem["detail"] as? String == "The operation exceeded its server timeout.")
    let activity = try await orders.timeoutActivity(attemptId: "wire")
    #expect(activity.active == 0 && activity.cancelled == 1 && activity.completed == 0)
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientReceivesServerTimeout() async throws {
    if let url = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
      try await verifyServerTimeout(at: url)
    } else {
      let router = Router()
      OrdersServer.API.register(on: router, delegate: Orders())
      try await Application(router: router).test(.ahc(.http)) { listener in
        let port = try #require(listener.port)
        try await verifyServerTimeout(at: "http://localhost:\(port)")
      }
    }
  }

  private func verifyServerTimeout(at url: String) async throws {
    let transport = URLSessionTransport(baseURL: .init(format: url))
    defer { transport.close() }
    let client = OrdersClient.API(transport: transport)
    let id = UUID().uuidString
    do {
      _ = try await client.attemptOrder(attemptId: id, slow: true).execute()
      Issue.record("The slow delegate returned a successful order")
    } catch let problem as GenericProblem {
      #expect(problem.status == 504)
      #expect(problem.title == "Gateway Timeout" && problem.type == "about:blank")
      #expect(problem.detail == "The operation exceeded its server timeout.")
    }
    let expired = try await client.timeoutActivity(attemptId: id).execute()
    #expect(expired.active == 0 && expired.cancelled == 1 && expired.completed == 0)

    let order: OrdersModels.Order = try await client.attemptOrder(attemptId: id, slow: false).execute()
    #expect(order.quantity == 4)
    let finished = try await client.timeoutActivity(attemptId: id).execute()
    #expect(finished.active == 0 && finished.cancelled == 1 && finished.completed == 1)
  }
#endif
