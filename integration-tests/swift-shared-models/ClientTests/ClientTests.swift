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
#endif

@Test func liveOrderRoute() async throws {
  let orders = Orders()
  let router = Router()
  OrdersServer.API.register(on: router, delegate: orders)
  let app = Application(router: router, configuration: .init(address: .hostname("127.0.0.1", port: 0)))
  try await app.test(.live) { client in
    let invalid = try await client.execute(uri: "/orders/7", method: .put,
      headers: [.contentType: "application/json"], body: .init(string: #"{"quantity":3}"#))
    #expect(invalid.status == .badRequest)
    let badPath = try await client.execute(uri: "/orders/no", method: .put,
      headers: [.contentType: "application/json"], body: .init(string: #"{"quantity":4}"#))
    #expect(badPath.status == .badRequest)
    let wrongMedia = try await client.execute(uri: "/orders/7", method: .put,
      headers: [.contentType: "text/plain"], body: .init(string: #"{"quantity":4}"#))
    #expect(wrongMedia.status == .unsupportedMediaType)
    #expect(await orders.ids.isEmpty)

    let response = try await client.execute(uri: "/orders/17", method: .put,
      headers: [.contentType: "application/json"], body: .init(string: #"{"quantity":4}"#))
    #expect(response.status == .ok)
    let order = try JSONDecoder().decode(OrdersModels.Order.self, from: Data(response.body.readableBytesView))
    #expect(order.quantity == 4)
    #expect(order.note == "received-17")

    let missing = try await client.execute(uri: "/orders/404", method: .put,
      headers: [.contentType: "application/json"], body: .init(string: #"{"quantity":4}"#))
    #expect(missing.status == .notFound)
    #expect(missing.headers[.contentType] == "application/problem+json")
    let problem = try JSONDecoder().decode(MissingOrderProblem.self, from: Data(missing.body.readableBytesView))
    #expect(problem.status == 404)
    #expect(await orders.ids == [17, 404])
  }
}

#if os(macOS)
  @Test func generatedClientCallsHummingbird() async throws {
    try await withOrdersServer { url in
      let transport = URLSessionTransport(baseURL: .init(format: url))
      defer { transport.close() }
      let client = OrdersClient.API(transport: transport)
      let original = try OrdersModels.Order(quantity: 4)
      let received: OrdersModels.Order = try await client.putOrder(orderId: 23, body: original).execute()
      #expect(received.quantity == 4)
      #expect(received.note == "received-23")
      do {
        _ = try await client.putOrder(orderId: 404, body: received).execute()
        Issue.record("Expected the declared missing-order Problem")
      } catch let error as OrdersModels.MissingOrderProblem {
        #expect(error.status == 404)
        #expect(error.type == "https://example.org/problems/missing-order")
      }
    }
  }
#endif
