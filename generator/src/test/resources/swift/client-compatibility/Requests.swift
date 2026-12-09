import Sunday
import SundayGenTest
import Testing

@Test func requestContentTypesFollowClientPreferences() throws {
  let transport = URLSessionTransport(baseURL: .init(format: "https://example.com"))
  defer { transport.close() }
  for preferences: [MediaType] in [[.cbor], [.plain, .cbor, .json], [.plain]] {
    let client = API(transport: transport, defaultContentTypes: preferences)
    let operation = try client.sendMessage(body: "message")
    #expect(operation.spec.contentTypes == preferences.filter { $0 == .json || $0 == .cbor })
  }
}
