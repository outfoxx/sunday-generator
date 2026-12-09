import Foundation
import Hummingbird
import HummingbirdTLS
import NIOSSL
import SundayHummingbird
import OrdersFixture
import OrdersServer

let env = ProcessInfo.processInfo.environment
if let dir = env["SUNDAY_ORDERS_TLS_DIR"] {
  var tls = try TLSConfiguration.makeServerConfiguration(
    certificateChain: NIOSSLCertificate.fromPEMFile(dir + "/server.pem").map { .certificate($0) },
    privateKey: .privateKey(NIOSSLPrivateKey(file: dir + "/server.key", format: .pem))
  )
  tls.certificateVerification = .noHostnameVerification
  tls.trustRoots = .file(dir + "/ca.pem")
  let pinned = try Data(contentsOf: URL(fileURLWithPath: dir + "/client.der"))
  let router = Router(context: PeerContext.self)
  try PeerAPI.register(on: router, delegate: AccessOrders(), security: .init(providers: [
    "peer": .mutualTLS { $0 == pinned ? .init(subject: "orders-device") : nil },
  ]))
  let app = try Application(router: router, server: .tls(tlsConfiguration: tls),
                            configuration: .init(address: .hostname("0.0.0.0", port: 8818)))
  try await app.runService()
} else {
  let router = Router()
  if CommandLine.arguments.dropFirst().contains("--raw") {
    OrdersServer.RawAPI.register(on: router, delegate: RawOrders())
  } else {
    OrdersServer.API.register(on: router, delegate: Orders())
    AsyncAPIFeeds.register(on: router)
    let check: SundayRelationship.Checker
    if let endpoint = env["SUNDAY_FGA_URL"] {
      guard let url = URL(string: endpoint), let store = env["SUNDAY_FGA_STORE"], let model = env["SUNDAY_FGA_MODEL"]
      else { fatalError("The OpenFGA fixture requires a URL, store and model") }
      check = SundayOpenFGA(endpoint: url, store: store, model: model).check
    } else {
      check = AccessOrders.fixtureCheck
    }
    try OrdersServer.AccessAPI.register(on: router, delegate: AccessOrders(), security: AccessOrders.security(check: check))
    let orders = SecuredOrders()
    try OrdersServer.SecuredRoutes.register(on: router, catalog: orders, protected: orders, security: SecuredOrders.security)
  }
  let app = Application(router: router, configuration: .init(address: .hostname("0.0.0.0", port: Int(env["SUNDAY_ORDERS_PORT"] ?? "8817")!)))
  try await app.runService()
}
