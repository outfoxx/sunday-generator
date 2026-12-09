import Foundation
import Hummingbird
import HummingbirdTesting
import SundayGenTest
import SundayHummingbird
import Testing

private struct Changes: APIDelegate {
  func watchOrderChanges() -> AsyncThrowingStream<SundayEventStream.Frame<API.WatchOrderChangesEvent>, any Error> {
    AsyncThrowingStream { continuation in
      continuation.yield(.event(.orderPlaced(OrderPlaced(orderId: 19, quantity: 4)), id: "placed-19"))
      continuation.yield(.heartbeat("ready\nid: ignored\nretry: 0"))
      continuation.yield(.retry(milliseconds: 750))
      continuation.yield(.event(.orderCancelled(OrderCancelled(orderId: 19, reason: "duplicate"))))
      continuation.finish()
    }
  }
}

@Test func namedOrderEventsOnTheWire() async throws {
  let router = Router()
  API.register(on: router, delegate: Changes())
  try await Application(router: router).test(.router) { client in
    let response = try await client.execute(uri: "/orders/changes", method: .get)
    #expect(response.status == .ok)
    #expect(response.headers[.contentType] == "text/event-stream")
    let records = String(decoding: response.body.readableBytesView, as: UTF8.self).components(separatedBy: "\n\n")
    try #require(records.count == 5 && records[4].isEmpty)
    #expect(records[0].hasPrefix("id: placed-19\nevent: order.placed\ndata: "))
    #expect(records[1] == ": ready\n: id: ignored\n: retry: 0")
    #expect(records[2] == "retry: 750")
    #expect(records[3].hasPrefix("event: order.cancelled\ndata: "))
  }
}
