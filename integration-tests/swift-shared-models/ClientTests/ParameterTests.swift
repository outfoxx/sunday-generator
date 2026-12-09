import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import Testing

@Test func invalidParametersStopBeforeDelegation() async throws {
  let orders = Orders()
  let router = Router()
  OrdersServer.API.register(on: router, delegate: orders)
  try await Application(router: router).test(.live) { client in
    let requestId = try #require(HTTPFields.Element.Name("x-request-id"))
    let weights = try #require(HTTPFields.Element.Name("x-weights"))
    let headers: HTTPFields = [requestId: "trace", .cookie: "session-id=session"]
    let path = "/orders/parameters"
    for (query, fields): (String, HTTPFields) in [
      ("", headers),
      ("?search=x", [.cookie: "session-id=session"]),
      ("?search=x", [requestId: "trace"]),
      ("?search=x&page=no", headers),
      ("?search=x&sort=first&active=yes", headers),
      ("?search=x", [requestId: "trace", .cookie: "session-id=session; visits=no"]),
      ("?search=x", [requestId: "trace", weights: "1,bad", .cookie: "session-id=session"]),
      ("?search=one&search=two", headers),
    ] {
      let response = try await client.execute(uri: path + query, method: .get, headers: fields)
      #expect(response.status == .badRequest)
    }
    #expect(await orders.parameterCalls == 0)
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientBindsParameters() async throws {
    if let baseURL = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
      try await verifyParameters(baseURL: baseURL)
    } else {
      let router = Router()
      OrdersServer.API.register(on: router, delegate: Orders())
      try await Application(router: router).test(.ahc(.http)) { listener in
        let port = try #require(listener.port)
        try await verifyParameters(baseURL: "http://localhost:\(port)")
      }
    }
  }

  private func verifyParameters(baseURL: String) async throws {
    let transport = URLSessionTransport(baseURL: Sunday.URI.Template(format: baseURL))
    defer { transport.close() }
    let client = OrdersClient.API(transport: transport)
    let search = "a+b & c=1/%25"
    let session = "a;b=c +/%🌱"
    let tags = ["a&b", "b,c", "b,c"]
    let sort = ["b,c", "a+b"]
    let bound = try await client.inspectParameters(
      search: search, page: 7, active: true, tag: tags, sort: sort,
      xRequestId: "trace-42", xWeights: [2, 5], sessionId: session, visits: 9
    ).execute()
    #expect(bound.search == search)
    #expect(bound.page == 7)
    #expect(bound.active == true)
    #expect(bound.tag == tags)
    #expect(bound.sort == sort)
    #expect(bound.requestId == "trace-42")
    #expect(bound.weights == [2, 5])
    #expect(bound.sessionId == session)
    #expect(bound.visits == 9)

    let omitted = try await client.inspectParameters(search: "", page: nil, xRequestId: "second", sessionId: "").execute()
    #expect(omitted.search == "")
    #expect(omitted.sessionId == "")
    #expect(omitted.page == 2)
    #expect(omitted.active == nil)
    #expect(omitted.tag == nil)
    #expect(omitted.sort == nil)
    #expect(omitted.weights == nil)
    #expect(omitted.visits == nil)
  }
#endif
