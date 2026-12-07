import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import Testing

// Includes invalid UTF-8, NUL, CRLF and two dash bytes.
private let uploadBytes = Data([0x00, 0xff, 0x80, 13, 10, 45, 45, 0x01])

@Test func multipartWireBindings() async throws {
  let router = Router()
  OrdersServer.API.register(on: router, delegate: Orders())
  try await Application(router: router).test(.live) { client in
    let boundary = "Order-Upload-ABC"
    let contentType = "multipart/form-data; boundary=\"\(boundary)\""
    func part(_ disposition: String, _ data: Data, _ media: String? = nil) -> Data {
      let header = media.map { "Content-Type: \($0)\r\n" } ?? ""
      return Data("--\(boundary)\r\nContent-Disposition: form-data; \(disposition)\r\n\(header)\r\n".utf8)
        + data + Data("\r\n".utf8)
    }
    let file = part("name=\"attachment\"; filename=\"invoice.bin\"", uploadBytes, "application/octet-stream")
    let caption = part("name=\"caption\"", Data("Résumé".utf8))
    let label = part("name=\"labels\"", Data("007".utf8))
    let end = Data("--\(boundary)--\r\n".utf8)
    let response = try await client.execute(uri: "/entities/upload", method: .post, headers: [.contentType: contentType],
      body: .init(bytes: file + label + caption + label + end))
    #expect(response.status == .ok)
    let bound = try JSONDecoder().decode(OrderUpload.self, from: Data(response.body.readableBytesView))
    #expect(bound.caption == "Résumé" && bound.labels == ["007", "007"] && bound.attachment == uploadBytes)

    let invalidRequests: [(String, Data)] = [
      (contentType, caption + end), (contentType, file + caption + caption + end),
      ("multipart/form-data", file + caption + end),
      (contentType, part("name=\"attachment\"", uploadBytes, "text/plain") + caption + end),
    ]
    for (header, bytes) in invalidRequests {
      let rejected = try await client.execute(uri: "/entities/upload", method: .post, headers: [.contentType: header],
        body: .init(bytes: bytes))
      #expect(rejected.status == .badRequest)
    }
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientUploadsMultipart() async throws {
    if let url = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
      try await verifyUpload(at: url)
    } else {
      let router = Router()
      OrdersServer.API.register(on: router, delegate: Orders())
      try await Application(router: router).test(.ahc(.http)) { listener in
        try await verifyUpload(at: "http://localhost:\(try #require(listener.port))")
      }
    }
  }

  private func verifyUpload(at url: String) async throws {
    let transport = URLSessionTransport(baseURL: .init(format: url))
    defer { transport.close() }
    let client = OrdersClient.API(transport: transport)
    for file in [uploadBytes, Data()] {
      let upload = OrderUpload(caption: "Résumé\r\n+ & %", labels: ["007", "true"], attachment: file)
      let operation = try client.uploadOrderFile(body: upload)
      let request = try await operation.transportRequest()
      let header = try #require(request.value(forHTTPHeaderField: "Content-Type"))
      let boundary = try #require(MediaType(header)?.parameter("boundary"))
      let wire = try #require(request.httpBody)
      #expect(wire.starts(with: Data("--\(boundary)\r\n".utf8)))
      #expect(wire.range(of: Data("filename=\"attachment\"".utf8)) != nil)
      #expect(wire.range(of: Data("\r\n\r\n".utf8) + file + Data("\r\n--\(boundary)".utf8)) != nil)
      let received = try await operation.execute()
      #expect(received.caption == upload.caption && received.labels == upload.labels && received.attachment == file)
    }
  }
#endif
