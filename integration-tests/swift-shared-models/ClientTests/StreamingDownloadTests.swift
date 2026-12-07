import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersServer
import Testing

@Test func unacceptableDownloadDoesNotStartProducer() async throws {
  let router = Router()
  let orders = Orders()
  OrdersServer.API.register(on: router, delegate: orders)
  try await Application(router: router).test(.ahc(.http)) { client in
    let response = try await client.execute(uri: "/downloads/file", method: .get, headers: [.accept: "application/json"])
    #expect(response.status == .notAcceptable)
    #expect(await orders.downloadState(downloadId: "file") == "unopened")
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday
  import Synchronization

  @Test func generatedClientStreamsAndCancelsDownloads() async throws {
    try await withOrdersServer { url in
      let transport = URLSessionTransport(baseURL: .init(format: url))
      defer { transport.close() }
      let client = OrdersClient.API(transport: transport)
      let prefix = Data([0, 0xff, 0x80])

      for cancel in [false, true] {
        let id = UUID().uuidString
        let received = Mutex(Data())
        let download = Task {
          try await client.streamDownload(downloadId: id).download { chunk in
            received.withLock { $0.append(chunk) }
          }
        }
        defer { download.cancel() }

        let deadline = ContinuousClock.now.advanced(by: .seconds(5))
        while received.withLock({ $0.count }) < prefix.count {
          guard ContinuousClock.now < deadline else { throw StreamFailure.timedOut }
          try await Task.sleep(for: .milliseconds(10))
        }
        #expect(received.withLock { $0 } == prefix)
        #expect(try await client.downloadState(downloadId: id).execute() == "waiting")

        if cancel {
          download.cancel()
          do {
            _ = try await download.value
            Issue.record("The cancelled download returned success")
          } catch is CancellationError {}
          let deadline = ContinuousClock.now.advanced(by: .seconds(5))
          while try await client.downloadState(downloadId: id).execute() != "cancelled" {
            guard ContinuousClock.now < deadline else { throw StreamFailure.timedOut }
            try await Task.sleep(for: .milliseconds(10))
          }
          #expect(received.withLock { $0 } == prefix)
        } else {
          try await client.releaseDownload(downloadId: id).execute()
          let response = try await download.value
          #expect(response.statusCode == 200 && response.mimeType == "application/octet-stream")
          #expect(received.withLock { $0 } == prefix + Data([13, 10, 0xfe]))
          #expect(try await client.downloadState(downloadId: id).execute() == "completed")
        }
      }
    }
  }
#endif
