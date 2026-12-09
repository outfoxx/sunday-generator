import Foundation
import Hummingbird
import HummingbirdTesting
import SundayGenTest
import SundayHummingbird
import Testing

private struct RawOrders: APIDelegate {
  init() {}

  func watchOrderChanges() -> AsyncThrowingStream<Data, any Error> {
    AsyncThrowingStream { continuation in
      continuation.yield(Data(": raw heartbeat\r\nretry: 60000\r\nretry-max: 750\r\nkeepalive: 30000\r\nx-trace: raw\r".utf8))
      continuation.yield(Data())
      continuation.yield(Data("\n\r\nid: raw/1\r\nevent: order.placed\r\n".utf8))
      continuation.yield(Data("data: {\"kind\":\"order.placed\",\"orderId\":19,\r\ndata: \"quantity\":4}\r\n\r\n".utf8))
      continuation.yield(Data("event: order.cancelled\nid: raw/2\ndata: {\"kind\":\"order.cancelled\",\"orderId\":19,\"reason\":\"".utf8))
      // Split a UTF-8 scalar across writes to exercise byte-oriented framing.
      let reason = Data("🚦 fermé\"}\n\n".utf8)
      continuation.yield(reason.prefix(2))
      continuation.yield(reason.dropFirst(2))
      continuation.finish()
    }
  }
}

@Test func rawOrderEventsOnTheWire() async throws {
  let router = Router()
  API.register(on: router, delegate: RawOrders())
  try await Application(router: router).test(.router) { client in
    let response = try await client.execute(uri: "/orders/changes", method: .get)
    #expect(response.status == .ok)
    #expect(response.headers[.contentType] == "text/event-stream")
    let expected = ": raw heartbeat\r\nretry: 60000\r\nretry-max: 750\r\nkeepalive: 30000\r\nx-trace: raw\r\n\r\n"
      + "id: raw/1\r\nevent: order.placed\r\ndata: {\"kind\":\"order.placed\",\"orderId\":19,\r\ndata: \"quantity\":4}\r\n\r\n"
      + "event: order.cancelled\nid: raw/2\ndata: {\"kind\":\"order.cancelled\",\"orderId\":19,\"reason\":\"🚦 fermé\"}\n\n"
    #expect(Data(response.body.readableBytesView) == Data(expected.utf8))
  }
}
