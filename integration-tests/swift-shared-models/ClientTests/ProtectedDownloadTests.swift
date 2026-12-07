import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import Testing

@Test func protectedDownloadChecksCredentialsBeforeOpeningFile() async throws {
  let orders = SecuredOrders()
  let router = Router()
  try SecuredRoutes.register(on: router, catalog: orders, protected: orders, security: SecuredOrders.security)
  try await Application(router: router).test(.ahc(.http)) { client in
    for (headers, status): (HTTPFields, HTTPResponse.Status) in [
      ([:], .unauthorized), ([.authorization: "Bearer writer"], .forbidden),
    ] {
      let response = try await client.execute(uri: "/protected-downloads/probe?scenario=ok", method: .get, headers: headers)
      #expect(response.status == status)
      let state = await orders.protectedDownloadActivity(downloadId: "probe")
      #expect(state.attempts == 0 && state.opened == 0 && state.active == 0)
    }
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday
  import Synchronization

  private typealias FileClient = OrdersClient.SecuredAPI<URLSessionTransport>

  /// Retains the delivered prefix independently of how URLSession splits transport chunks.
  private final class Download: Sendable {
    let id = UUID().uuidString
    let client: FileClient
    let bytes = Mutex(Data())

    init(_ client: FileClient) { self.client = client }

    func start(_ scenario: String) -> Task<HTTPURLResponse, any Error> {
      Task {
        try await client.downloadProtectedFile(downloadId: id, scenario: scenario).download { chunk in
          self.bytes.withLock { $0.append(chunk) }
        }
      }
    }

    func waitForPrefix(_ expected: Data) async throws {
      let deadline = ContinuousClock.now.advanced(by: .seconds(5))
      while bytes.withLock({ $0.count }) < expected.count {
        guard ContinuousClock.now < deadline else { throw StreamFailure.timedOut }
        try await Task.sleep(for: .milliseconds(10))
      }
      try #require(bytes.withLock { $0 } == expected)
      let state = try await client.protectedDownloadActivity(downloadId: id).execute()
      #expect(state.opened == 1 && state.active == 1 && state.outcome == "waiting")
    }

    func release() async throws { try await client.resumeProtectedDownload(downloadId: id).execute() }

    func checkClosed(_ outcome: String, attempts: Int = 1) async throws {
      let deadline = ContinuousClock.now.advanced(by: .seconds(5))
      while true {
        let state = try await client.protectedDownloadActivity(downloadId: id).execute()
        if state.active == 0 {
          #expect(state.opened == 1 && state.attempts == attempts && state.outcome == outcome)
          return
        }
        guard ContinuousClock.now < deadline else { throw StreamFailure.timedOut }
        try await Task.sleep(for: .milliseconds(10))
      }
    }
  }

  @Test func generatedClientReceivesProtectedDownloads() async throws {
    if let url = ProcessInfo.processInfo.environment["SUNDAY_ORDERS_TEST_URL"] {
      try await verifyProtectedDownloads(at: url)
    } else {
      let orders = SecuredOrders()
      let router = Router()
      try SecuredRoutes.register(on: router, catalog: orders, protected: orders, security: SecuredOrders.security)
      try await Application(router: router).test(.ahc(.http)) { listener in
        try await verifyProtectedDownloads(at: "http://localhost:\(try #require(listener.port))")
      }
    }
  }

  private func verifyProtectedDownloads(at baseURL: String) async throws {
    let url = try #require(URL(string: baseURL))
    func client(_ token: String) throws -> FileClient {
      try createSecuredAPI(config: .init(documentBaseURL: url), transportFactory: { URLSessionTransport(settings: $0) },
                           credentials: .init(ordersBearer: BearerCredentials(token: token)))
    }
    let north = try client("reader")
    let south = try client("other-reader")
    let writer = try client("writer")
    let anonymous = FileClient(transport: URLSessionTransport(baseURL: .init(format: baseURL)))
    defer { [north, south, writer, anonymous].forEach { $0.transport.close() } }

    for (caller, status) in [(anonymous, 401), (writer, 403)] {
      let id = UUID().uuidString
      do {
        _ = try await caller.downloadProtectedFile(downloadId: id, scenario: "ok").download { _ in
          Issue.record("A rejected caller received file bytes")
        }
        Issue.record("A rejected download completed")
      } catch let problem as HTTP.StatusProblem {
        #expect(problem.status == status)
      }
      let state = try await north.protectedDownloadActivity(downloadId: id).execute()
      #expect(state.attempts == 0 && state.opened == 0 && state.active == 0)
    }

    let northFile = Data([0, 255, 1, 128])
    let southFile = Data([254, 0, 128, 2])
    let first = Download(north)
    let second = Download(south)
    let firstTask = first.start("retry-before")
    let secondTask = second.start("ok")
    defer { firstTask.cancel(); secondTask.cancel() }
    try await first.waitForPrefix(northFile.prefix(2))
    try await second.waitForPrefix(southFile.prefix(2))
    try await second.release()
    #expect(try await secondTask.value.statusCode == 200)
    try await first.release()
    #expect(try await firstTask.value.statusCode == 200)
    #expect(first.bytes.withLock { $0 } == northFile && second.bytes.withLock { $0 } == southFile)
    try await first.checkClosed("completed", attempts: 2)
    try await second.checkClosed("completed")

    let idle = Download(north)
    let idleTask = idle.start("ok")
    defer { idleTask.cancel() }
    try await idle.waitForPrefix(northFile.prefix(2))
    idleTask.cancel()
    do {
      _ = try await idleTask.value
      Issue.record("Cancelled download reported success")
    } catch is CancellationError {}
    try await idle.checkClosed("cancelled")
    #expect(idle.bytes.withLock { $0 } == northFile.prefix(2))

    let broken = Download(south)
    let brokenTask = broken.start("fail-after")
    defer { brokenTask.cancel() }
    try await broken.waitForPrefix(southFile.prefix(2))
    try await broken.release()
    do {
      _ = try await brokenTask.value
      Issue.record("Incomplete response reported success")
    } catch let error as URLError {
      #expect(error.code != .cancelled)
    }
    try await broken.checkClosed("failed")
    #expect(broken.bytes.withLock { $0 } == southFile.prefix(2))
  }
#endif
