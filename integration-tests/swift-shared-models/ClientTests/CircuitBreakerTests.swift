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

  @Test func generatedClientObservesBreakerRecovery() async throws {
    if let url = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
      try await verifyRecovery(at: url)
    } else {
      let router = Router()
      OrdersServer.API.register(on: router, delegate: Orders())
      try await Application(router: router).test(.ahc(.http)) { listener in
        let port = try #require(listener.port)
        try await verifyRecovery(at: "http://localhost:\(port)")
      }
    }
  }

  private func verifyRecovery(at url: String) async throws {
    let transport = URLSessionTransport(baseURL: .init(format: url))
    defer { transport.close() }
    let client = OrdersClient.API(transport: transport)
    let id = UUID().uuidString

    // The fourth call fills the window. Eviction brings it to three failures on call six.
    for outcome in ["busy", "missing", "busy", "ok", "busy", "busy"] {
      do {
        let order = try await client.breakerOrder(attemptId: id, outcome: outcome).execute()
        #expect(outcome == "ok" && order.quantity == 4)
      } catch let problem as OrderBusyProblem {
        #expect(outcome == "busy" && problem.status == 503)
      } catch let problem as MissingOrderProblem {
        #expect(outcome == "missing" && problem.status == 404)
      }
    }
    do {
      _ = try await client.breakerOrder(attemptId: id, outcome: "ok").execute()
      Issue.record("Expected an open-circuit Problem")
    } catch let problem as GenericProblem {
      #expect(problem.status == 503 && problem.title == "Service Unavailable")
      #expect(problem.type == "about:blank" && problem.detail == "The operation's circuit breaker is open.")
    }
    #expect(try await client.breakerCalls(attemptId: id).execute() == 6)
    let independent = try await client.independentOrder(attemptId: id).execute()
    #expect(independent.quantity == 8)

    try await Task.sleep(for: .seconds(1))
    for _ in 0..<3 {
      let recovered = try await client.breakerOrder(attemptId: id, outcome: "ok").response()
      #expect(recovered.statusCode == 200 && recovered.result.quantity == 4)
    }
    #expect(try await client.breakerCalls(attemptId: id).execute() == 9)
  }
#endif
