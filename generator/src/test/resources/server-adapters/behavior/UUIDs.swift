import Foundation
import Hummingbird
import HummingbirdTesting
import SundayGenTest
import Testing

private struct UUIDs: APIDelegate {
  func read(id: UUID, other: UUID?, fallback: UUID) -> String {
    [id.uuidString, other?.uuidString ?? "absent", fallback.uuidString].joined(separator: "|")
  }
}

@Test func validatesUUIDSpellingBeforeConversion() async throws {
  let id = "aabbccdd-1122-3344-5566-778899aabbcc"
  let fallback = "abcdefab-1122-3344-5566-778899aabbcc"
  let router = Router()
  API.register(on: router, delegate: UUIDs())
  try await Application(router: router).test(.router) { client in
    let absent = try await client.execute(uri: "/ids/\(id)", method: .get)
    #expect(absent.status == .ok)
    #expect(String(buffer: absent.body) == "\(id.uppercased())|absent|\(fallback.uppercased())")

    let present = try await client.execute(uri: "/ids/\(id)?other=\(id)", method: .get)
    #expect(present.status == .ok)
    #expect(String(buffer: present.body) == "\(id.uppercased())|\(id.uppercased())|\(fallback.uppercased())")

    for uri in ["/ids/\(id.uppercased())", "/ids/\(id)?other=\(id.uppercased())", "/ids/abcd", "/ids/\(id)?other=abcd"] {
      let rejected = try await client.execute(uri: uri, method: .get)
      #expect(rejected.status == .badRequest)
    }
  }
}
