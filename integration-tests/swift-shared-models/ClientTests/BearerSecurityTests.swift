import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import SundayHummingbird
import Testing

@Test func missingBearerValidatorPreventsRegistration() async throws {
  let router = Router()
  let orders = SecuredOrders()
  do {
    try OrdersServer.SecuredRoutes.register(on: router, catalog: orders, protected: orders, security: .init())
    Issue.record("Registered routes without their required validator")
  } catch let error as SundayBearerSecurity.MissingValidator {
    #expect(error.provider == "orderReaders")
  }
  try await Application(router: router).test(.live) { client in
    for uri in ["/public-order", "/orders/4"] {
      let response = try await client.execute(uri: uri, method: .get)
      #expect(response.status == .notFound)
    }
  }
}

@Test func bearerAuthorizationPrecedesDelegation() async throws {
  let orders = SecuredOrders()
  let router = Router()
  try OrdersServer.SecuredRoutes.register(on: router, catalog: orders, protected: orders, security: SecuredOrders.security)
  try await Application(router: router).test(.live) { client in
    let absent = try await client.execute(uri: "/orders/4", method: .get)
    #expect(absent.status == .unauthorized)
    #expect(absent.headers[.wwwAuthenticate] == "Bearer")
    let rejected = try await client.execute(uri: "/orders/4", method: .get, headers: [.authorization: "Bearer unknown"])
    #expect(rejected.status == .unauthorized)
    #expect(rejected.headers[.wwwAuthenticate] == #"Bearer error="invalid_token""#)
    let forbidden = try await client.execute(uri: "/orders/4", method: .get, headers: [.authorization: "Bearer writer"])
    #expect(forbidden.status == .forbidden)
    #expect(forbidden.headers[.wwwAuthenticate] == #"Bearer error="insufficient_scope""#)
    #expect(await orders.reads == 0)

    let accepted = try await client.execute(uri: "/orders/4", method: .get, headers: [.authorization: "bearer reader"])
    #expect(accepted.status == .ok)
    let order = try JSONDecoder().decode(Order.self, from: Data(accepted.body.readableBytesView))
    #expect(order.quantity == 4)
    #expect(order.note == "reader-17")
    let anonymous = try await client.execute(uri: "/public-order", method: .get)
    #expect(anonymous.status == .ok)
    #expect(await orders.reads == 1)
    #expect(await orders.publicReads == 1)
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientReadsProtectedOrder() async throws {
    if let url = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
      try await verifyOrdersSecurity(baseURL: url)
    } else {
      let router = Router()
      let orders = SecuredOrders()
      try OrdersServer.SecuredRoutes.register(on: router, catalog: orders, protected: orders, security: SecuredOrders.security)
      try await Application(router: router).test(.ahc(.http)) { listener in
        let port = try #require(listener.port)
        try await verifyOrdersSecurity(baseURL: "http://localhost:\(port)")
      }
    }
  }

  private func verifyOrdersSecurity(baseURL: String) async throws {
    let anonymous = OrdersClient.SecuredAPI(transport: URLSessionTransport(baseURL: .init(format: baseURL)))
    defer { anonymous.transport.close() }
    let publicOrder: Order = try await anonymous.publicOrder().execute()
    #expect(publicOrder.quantity == 2 && publicOrder.note == nil)
    do {
      _ = try await anonymous.readOrder(orderId: 4).execute()
      Issue.record("Accepted an anonymous order read")
    } catch let problem as HTTP.StatusProblem {
      #expect(problem.status == 401)
    }

    let url = try #require(URL(string: baseURL))
    for (token, status) in [("unknown", 401), ("writer", 403), ("reader", 200)] {
      let client = try createSecuredAPI(config: .init(documentBaseURL: url),
                                        transportFactory: { URLSessionTransport(settings: $0) },
                                        credentials: .init(ordersBearer: BearerCredentials(token: token)))
      defer { client.transport.close() }
      do {
        let response = try await client.readOrder(orderId: 4).response()
        #expect(response.statusCode == status)
        let order: OrdersModels.Order = response.result
        #expect(order.quantity == 4 && order.note == "reader-17")
      } catch let rejection as TokenRejectedError {
        #expect(status == 401 && rejection.response.statusCode == 401)
        #expect(rejection.response.value(forHTTPHeaderField: "WWW-Authenticate") == #"Bearer error="invalid_token""#)
      } catch let problem as HTTP.StatusProblem {
        #expect(status == 403 && problem.status == status)
      }
    }
  }
#endif
