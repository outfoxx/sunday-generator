import Foundation
import Sunday
import SundayGenTest
import Testing

@Test func uploadFallsBackToOctetStreamWithDefaultEncoders() async throws {
  let transport = URLSessionTransport(baseURL: .init(format: "https://example.com"))
  defer { transport.close() }
  let body = Data([1, 2, 3])
  let pdf = try MediaType(valid: "application/pdf")
  let operation = try API(transport: transport).createUpload(body: body)
  #expect(operation.spec.contentTypes == [pdf, .octetStream])
  let request = try await operation.transportRequest()
  #expect(request.value(forHTTPHeaderField: "Content-Type") == MediaType.octetStream.value)
  #expect(request.httpBody == body)
}

@Test func requestContentTypesFollowClientPreferences() async throws {
  let pdf = try MediaType(valid: "application/pdf")
  let encoders = MediaTypeEncoders.Builder().registerDefault().register(encoder: DataEncoder.default, forTypes: pdf)
  let transport = URLSessionTransport(baseURL: .init(format: "https://example.com"), mediaTypeEncoders: encoders.build())
  defer { transport.close() }
  let body = Data([1, 2, 3])
  let cases: [([MediaType], [MediaType])] = [
    ([], [pdf, .octetStream]),
    ([.json], [pdf, .octetStream]),
    ([.octetStream], [.octetStream, pdf]),
    ([.json, .octetStream, pdf, .octetStream], [.octetStream, pdf]),
  ]
  for (preferences, expected) in cases {
    let client = API(transport: transport, defaultContentTypes: preferences)
    let operation = try client.createUpload(body: body)
    #expect(operation.spec.contentTypes == expected)
    let request = try await operation.transportRequest()
    #expect(request.value(forHTTPHeaderField: "Content-Type") == expected.first?.value)
    #expect(request.httpBody == body)
  }
}
