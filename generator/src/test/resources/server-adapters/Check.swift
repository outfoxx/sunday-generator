import Hummingbird
import HummingbirdTesting
import SundayGenTest
import SundayHummingbird
import Testing

private actor Delegate: AccountsAPIDelegate, EventsAPIDelegate {
  private(set) var streamCalls = 0

  func getAccount(accountId: String) -> String { "café " + accountId }

  func streamEvents() -> AsyncThrowingStream<String, any Error> {
    streamCalls += 1
    return AsyncThrowingStream { continuation in
      continuation.yield("ready")
      continuation.finish()
    }
  }
}

@Test func servesPlainTextAndRequiresTheAsyncAPIServerCredential() async throws {
  let router = Router()
  let delegate = Delegate()
  let security = SundaySecurity(validators: ["bearerAuth": { token in
    token == "reader" ? .init(subject: token) : nil
  }])
  try AccountsAPI.register(on: router, delegate: delegate, security: security)
  try EventsAPI.register(on: router, delegate: delegate, security: security)
  try await Application(router: router).test(.router) { client in
    let account = try await client.execute(uri: "/accounts/42", method: .get,
                                           headers: [.authorization: "Bearer reader", .accept: "text/plain"])
    #expect(account.status == .ok)
    #expect(account.headers[.contentType] == "text/plain")
    #expect(Array(account.body.readableBytesView) == Array("café 42".utf8))
    let denied = try await client.execute(uri: "/events", method: .get)
    #expect(denied.status == .unauthorized)
    #expect(await delegate.streamCalls == 0)
    let events = try await client.execute(uri: "/events", method: .get, headers: [.authorization: "Bearer reader"])
    #expect(events.status == .ok)
    #expect(String(buffer: events.body).contains("ready"))
    #expect(await delegate.streamCalls == 1)
  }
}
