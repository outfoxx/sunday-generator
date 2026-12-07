import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import Testing

@Test func entityBindingsOnTheWire() async throws {
  let router = Router()
  OrdersServer.API.register(on: router, delegate: Orders())
  try await Application(router: router).test(.live) { client in
    let path = "/entities/order?copies=4"
    // {"quantity": 8}, encoded independently of the server's encoder.
    let order: [UInt8] = [0xa1, 0x68] + Array("quantity".utf8) + [8]
    let response = try await client.execute(uri: path, method: .post, headers: [
      .contentType: "application/cbor", .accept: "application/json;q=0, application/*;q=0.8",
    ], body: .init(bytes: order))
    #expect(response.status == .ok)
    #expect(response.headers[.contentType] == "application/cbor")
    #expect(response.headers[.vary] == "Accept")
    let asJSON = try await client.execute(uri: path, method: .post, headers: [
      .contentType: "application/cbor", .accept: "application/json",
    ], body: .init(bytes: order))
    #expect(try JSONDecoder().decode(Order.self, from: Data(asJSON.body.readableBytesView)).quantity == 8)
    for (content, accept, body, expected): (String, String, [UInt8], HTTPResponse.Status) in [
      ("application/json", "*/*", [], .badRequest),
      ("application/cbor", "*/*", [0xff], .badRequest),
      ("text/plain", "*/*", [65], .unsupportedMediaType),
      ("application/cbor", "image/*", order, .notAcceptable),
    ] {
      let result = try await client.execute(uri: path, method: .post, headers: [.contentType: content, .accept: accept],
                                            body: .init(bytes: body))
      #expect(result.status == expected)
    }
    for query in [
      "labels=one&words=x&filter[name]=yes&filter[count]=1",
      "labels=one%7Ctwo&words=x&filter[name]=yes&filter[count]=0",
    ] {
      let result = try await client.execute(uri: "/entities/fields/1,2?" + query, method: .get)
      #expect(result.status == .badRequest)
    }
    let invalid = try await client.execute(uri: "/entities/order?copies=3", method: .post)
    #expect(invalid.status == .badRequest)
    #expect(String(buffer: invalid.body).contains("multiple_of"))
    let missing = try await client.execute(uri: "/entities/bytes", method: .post)
    #expect(missing.status == .badRequest)
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientRoundTripsEntities() async throws {
    if let url = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
      try await verifyEntities(at: url)
    } else {
      let router = Router()
      OrdersServer.API.register(on: router, delegate: Orders())
      try await Application(router: router).test(.ahc(.http)) { listener in
        try await verifyEntities(at: "http://localhost:\(try #require(listener.port))")
      }
    }
  }

  private func verifyEntities(at url: String) async throws {
    let transport = URLSessionTransport(baseURL: .init(format: url))
    defer { transport.close() }
    let client = OrdersClient.API(transport: transport)
    let cborTransport = URLSessionTransport(baseURL: .init(format: url),
      mediaTypeEncoders: MediaTypeEncoders.Builder().registerURL().registerCBOR().build(),
      mediaTypeDecoders: MediaTypeDecoders.Builder().registerCBOR().build())
    defer { cborTransport.close() }
    let paths = try await client.collectPathFields(labels: ["a/b", "c+d"], codes: [1, 2]).execute()
    #expect(paths == ["a/b", "c+d", "1", "2"])
    let fields = try await client.collectFields(ids: [1, 2], labels: ["a,b", "c+d"], words: ["ice cream", "x+y"],
                                                filter: try FieldFilter(name: "007", count: 5)).execute()
    #expect(fields == ["1", "2", "a,b", "c+d", "ice cream", "x+y", "007", "5"])
    let image = try await client.echoImageType(contentType: "image/png", body: Data([0, 255])).execute()
    #expect(image == "image/png 2")
    try await client.clearBytes().execute()
    let absent = try await client.submitEntity(copies: 4).execute()
    #expect(absent.quantity == 4)
    let order = try OrdersModels.Order(quantity: 8, note: "plus + & equals =")
    let json = try await client.submitEntity(copies: 4, body: order).execute()
    #expect(json.quantity == 8 && json.note == order.note)
    let cborClient = OrdersClient.API(transport: cborTransport)
    let cbor = try await cborClient.submitEntity(copies: 4, body: order).response()
    #expect(cbor.headers.contentType == .cbor)
    #expect(cbor.result.quantity == 8 && cbor.result.note == order.note)
    let read = try await client.readOrderForm().execute()
    #expect(read.quantity == 6 && read.note == "007 + &" && read.labels == ["1", "true"])
    let submitted = try OrderForm(quantity: 8, note: "007 + &", labels: ["1", "true"])
    let form = try await client.submitOrderForm(body: submitted).execute()
    #expect(form.quantity == 8 && form.note == submitted.note && form.labels == submitted.labels)
    for bytes in [Data([0, 0x80, 0xff]), Data()] {
      let result = try await client.echoBytes(body: bytes).execute()
      #expect(result == bytes)
    }
  }
#endif
