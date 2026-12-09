import Foundation
import Hummingbird
import SundayGenTest
import Testing

private actor UUIDs: IdentifiersAPIDelegate {
  private var calls = 0

  func read(id: UUID, other: UUID?, fallback: UUID) -> String {
    calls += 1
    return [id.uuidString, other?.uuidString ?? "absent", fallback.uuidString, String(calls)].joined(separator: "|")
  }
}

@Test func validatesUUIDSpellingBeforeConversion() async throws {
  let router = Router()
  IdentifiersAPI.register(on: router, delegate: UUIDs())
  try await checkWire(router, suite: "uuids")
}
