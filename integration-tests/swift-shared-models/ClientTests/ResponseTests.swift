import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import Testing

@Test func declaredResponsesOnTheWire() async throws {
  let router = Router()
  OrdersServer.API.register(on: router, delegate: Orders())
  try await Application(router: router).test(.live) { client in
    let created = try await client.execute(uri: "/orders", method: .post, headers: [.contentType: "application/json"],
                                           body: .init(string: #"{"quantity":6}"#))
    #expect(created.status == .created)
    #expect(created.headers[.location] == "/orders/6")
    let revision = try #require(HTTPFields.Element.Name("X-Revision"))
    #expect(created.headers[revision] == nil)
    let body = try JSONDecoder().decode(Order.self, from: Data(created.body.readableBytesView))
    #expect(body.quantity == 6)
    #expect(body.note == "created")

    let empty = try await client.execute(uri: "/orders", method: .post, headers: [.contentType: "application/json"],
                                         body: .init(string: #"{"quantity":6,"note":"unchanged"}"#))
    #expect(empty.status == .noContent)
    #expect(empty.body.readableBytes == 0)
    #expect(empty.headers[.location] == nil)

    let missing = try await client.execute(uri: "/orders", method: .post, headers: [.contentType: "application/json"],
                                           body: .init(string: #"{"quantity":8,"note":"missing"}"#))
    #expect(missing.status == .notFound)
    #expect(missing.headers[.contentType] == "application/problem+json")
    let parent = try #require(HTTPFields.Element.Name("X-Parent-Id"))
    #expect(missing.headers[parent] == "8")
    let problem = try JSONDecoder().decode(MissingOrderProblem.self, from: Data(missing.body.readableBytesView))
    #expect(problem.status == 404)
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientReceivesCreatedOrder() async throws {
    if let url = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
      try await verifyCreatedOrder(baseURL: url)
    } else {
      let router = Router()
      OrdersServer.API.register(on: router, delegate: Orders())
      try await Application(router: router).test(.ahc(.http)) { listener in
        let port = try #require(listener.port)
        try await verifyCreatedOrder(baseURL: "http://localhost:\(port)")
      }
    }
  }

  private func verifyCreatedOrder(baseURL: String) async throws {
    let transport = URLSessionTransport(baseURL: Sunday.URI.Template(format: baseURL))
    defer { transport.close() }
    let client = OrdersClient.API(transport: transport)
    let order = try OrdersModels.Order(quantity: 12, note: "create")
    let response = try await client.createOrder(body: order).response()
    #expect(response.statusCode == 201)
    #expect(response.header(named: "Location") == "/orders/12")
    #expect(response.header(named: "x-revision") == "1")
    #expect(response.header(named: "X-Tags") == "new, order")
    #expect(response.result.quantity == 12)
    #expect(response.result.note == "created")
  }
#endif
