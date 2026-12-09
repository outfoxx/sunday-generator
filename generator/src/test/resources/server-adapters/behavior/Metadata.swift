import Hummingbird
import SundayGenTest
import SundayHummingbird
import Testing

private struct Cursor: CursorAPIDelegate {
  func resume(lastEventID: String?) -> AsyncThrowingStream<SundayEventStream.Frame<String>, any Error> {
    AsyncThrowingStream { output in
      if lastEventID == "cursor/1" {
        output.yield(.event("resumed", id: "", retryMilliseconds: 0))
      } else {
        output.yield(.heartbeat("waiting"))
        output.yield(.event("first", id: "cursor/1", retryMilliseconds: 1200))
      }
      output.finish()
    }
  }
}

@Test func sharedMetadata() async throws {
  let router = Router()
  CursorAPI.register(on: router, delegate: Cursor())
  try await checkWire(router, suite: "metadata")
}
