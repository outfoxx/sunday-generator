import Foundation
import OrdersServer

package struct RawOrders: RawAPIDelegate {
  package init() {}

  package func watchOrderChanges() -> AsyncThrowingStream<Data, any Error> {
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
