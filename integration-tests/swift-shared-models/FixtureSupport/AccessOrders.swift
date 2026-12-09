import Foundation
import OrdersModels
import OrdersServer
import SundayHummingbird

package actor AccessOrders: AccessAPIDelegate, PeerAPIDelegate {
  package init() {}
  package private(set) var calls = 0

  package static func security(check: @escaping SundayRelationship.Checker) -> SundaySecurity {
    .init(providers: [
      "oauth": .bearer { token in
        switch token {
        case "reader": .init(subject: "service", permissions: ["read"], claims: ["account": "alice"])
        case "unscoped": .init(subject: "service")
        default: nil
        }
      },
      "oidc": .bearer { $0 == "identity-token" ? .init(subject: "oidc-user", permissions: ["read"]) : nil },
      "tenant": .apiKey { $0 == "tenant-key" ? .init(subject: "tenant", permissions: ["read"]) : nil },
      "queryKey": .apiKey { $0 == "query-key" ? .init(subject: "query-user") : nil },
      "cookieKey": .apiKey { $0 == "cookie-key" ? .init(subject: "cookie-user") : nil },
      "password": .basic { name, password in
        name == "alice" && password == "read:orders" ? .init(subject: name, permissions: ["inspect"]) : nil
      },
    ], subjects: [["oauth", "tenant"]: "oauth", ["queryKey", "cookieKey"]: "queryKey"], relationshipChecker: check)
  }

  package static func fixtureCheck(_ tuple: SundayRelationship.Tuple) -> Bool {
    tuple.user == "user:alice" && tuple.object == "order:4" && tuple.relation == "viewer"
  }

  package func inspectOrder(orderId: Int) throws -> Order {
    calls += 1
    return try Order(quantity: orderId, note: SundaySecurity.Identity.current?.subject)
  }
  package func identifiedOrder() throws -> Order { try inspectOrder(orderId: 2) }
  package func keyedOrder() throws -> Order { try inspectOrder(orderId: 2) }
  package func peerOrder() throws -> Order { try inspectOrder(orderId: 2) }
}
