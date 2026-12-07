import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import SundayHummingbird
import Testing

@Test func securityAlternativesAndRelationshipsBeforeDelegation() async throws {
  let router = Router()
  let orders = AccessOrders()
  struct Unavailable: Error {}
  try OrdersServer.AccessAPI.register(on: router, delegate: orders, security: AccessOrders.security { tuple in
    if tuple.object == "order:8" { throw Unavailable() }
    return AccessOrders.fixtureCheck(tuple)
  })
  try await Application(router: router).test(.live) { client in
    let missing = try await client.execute(uri: "/access/orders/4", method: .get)
    #expect(missing.status == .unauthorized)
    #expect(missing.headers[.wwwAuthenticate]?.contains("Basic") == true)
    #expect(missing.headers[.wwwAuthenticate]?.contains("Bearer") == true)
    let partial = try await client.execute(uri: "/access/orders/4", method: .get, headers: [.authorization: "Bearer reader"])
    #expect(partial.status == .unauthorized)
    let tenant = try #require(HTTPFields.Element.Name("X-Tenant"))
    let forbidden = try await client.execute(uri: "/access/orders/4", method: .get,
                                              headers: [.authorization: "Bearer unscoped", tenant: "tenant-key"])
    #expect(forbidden.status == .forbidden)
    #expect(forbidden.headers[.wwwAuthenticate] == #"Bearer error="insufficient_scope""#)
    let headers: HTTPFields = [.authorization: "Bearer reader", tenant: "tenant-key"]
    let denied = try await client.execute(uri: "/access/orders/6", method: .get, headers: headers)
    #expect(denied.status == .forbidden)
    let unavailable = try await client.execute(uri: "/access/orders/8", method: .get, headers: headers)
    #expect(unavailable.status == .internalServerError)
    let missingKey = try await client.execute(uri: "/access/keys?q-key=query-key", method: .get)
    #expect(missingKey.status == .unauthorized)
    #expect(await orders.calls == 0)
    let allowed = try await client.execute(uri: "/access/orders/4", method: .get, headers: headers)
    #expect(allowed.status == .ok)
    #expect(await orders.calls == 1)
  }
}

#if os(macOS)
import OrdersClient
import Sunday

private struct AccessToken: TokenProvider {
  let identity: String
  func configure(_: SecurityBinding) -> TokenConfiguration { .init(clientIdentity: identity) }
  func acquire(_: TokenRequest) async throws -> TokenSet { .init(accessToken: identity) }
}

@Test func generatedClientUsesSecurityAlternatives() async throws {
  if let url = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
    try await checkAccess(at: url)
  } else {
    let router = Router()
    try OrdersServer.AccessAPI.register(on: router, delegate: AccessOrders(),
                                        security: AccessOrders.security(check: AccessOrders.fixtureCheck))
    try await Application(router: router).test(.ahc(.http)) { listener in
      let port = try #require(listener.port)
      try await checkAccess(at: "http://localhost:\(port)")
    }
  }
}

private func checkAccess(at address: String) async throws {
  let url = try #require(URL(string: address))
  for alternative in [AccessAPISecurityAlternative.oauthAndTenant, .password] {
    let client = try createAccessAPI(config: .init(documentBaseURL: url),
      transportFactory: { URLSessionTransport(settings: $0) },
      credentials: .init(oauth: ProviderCredentials(provider: AccessToken(identity: "reader")),
                         tenant: ApiKeyCredentials(key: "tenant-key"),
                         password: BasicCredentials(username: "alice", password: "read:orders"),
                         oidc: ProviderCredentials(provider: AccessToken(identity: "identity-token")),
                         queryKey: ApiKeyCredentials(key: "query-key"), cookieKey: ApiKeyCredentials(key: "cookie-key")),
      securitySelection: ["inspectOrder": alternative])
    defer { client.transport.close() }
    let order: Order = try await client.inspectOrder(orderId: 4).execute()
    #expect(order.quantity == 4)
    #expect(order.note == (alternative == .password ? "alice" : "service"))
    do {
      _ = try await client.inspectOrder(orderId: 6).execute()
      Issue.record("Expected a relationship denial for order 6")
    } catch let error as HTTP.StatusProblem { #expect(error.status == 403) }
    #expect(try await client.identifiedOrder().execute().note == "oidc-user")
    #expect(try await client.keyedOrder().execute().note == "query-user")
  }
}
#endif
