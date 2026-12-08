import Foundation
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

private struct HTTPCase: Decodable {
  let method: String
  let path: String
  let authenticated: Bool
  let status: Int
  let delegateCalls: Int
  let mediaType: String?
  let body: String?
}

private actor Users: UsersAPIDelegate {
  private(set) var calls = 0

  func getUser(userId: String) throws -> String {
    calls += 1
    let identity = try #require(SundaySecurity.Identity.current)
    return userId + ":" + identity.subject
  }

  func createUser() -> String {
    calls += 1
    return "created"
  }

  func optionalUser() -> String {
    calls += 1
    return "optional"
  }

  func mixedUser() -> String {
    calls += 1
    return "mixed"
  }
}

@Test func sharedUsersHTTPBehavior() async throws {
  let file = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent()
    .appendingPathComponent("users-http.json")
  let cases = try JSONDecoder().decode([HTTPCase].self, from: Data(contentsOf: file))
  let users = Users()
  let router = Router()
  try UsersAPI.register(on: router, delegate: users, security: .init(validators: ["bearerAuth": { token in
    token == "reader" ? .init(subject: "Renée") : nil
  }]))
  try await Application(router: router).test(.router) { client in
    for example in cases {
      let before = await users.calls
      var headers: HTTPFields = [.accept: "text/plain"]
      if example.authenticated { headers[.authorization] = "Bearer reader" }
      let response = try await client.execute(
        uri: example.path, method: try #require(.init(rawValue: example.method)), headers: headers
      )
      #expect(response.status.code == example.status)
      #expect(await users.calls - before == example.delegateCalls)
      if let media = example.mediaType {
        #expect(response.headers[.contentType]?.split(separator: ";").first?.lowercased() == media)
      }
      if let body = example.body {
        #expect(Array(response.body.readableBytesView) == Array(body.utf8))
      }
    }
  }
}
