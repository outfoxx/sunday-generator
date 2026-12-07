import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import OrdersServer
import Testing

@Test func streamingUploadBindings() async throws {
  let router = Router()
  let orders = Orders()
  OrdersServer.API.register(on: router, delegate: orders)
  try await Application(router: router).test(.ahc(.http)) { client in
    for (scenario, expectedAttempts, expectedStatus): (String, Int, HTTPResponse.Status) in [
      ("retry-before-read", 2, .ok), ("fail-after-read", 1, .serviceUnavailable),
    ] {
      let response = try await client.execute(uri: "/stream-uploads/\(scenario)?scenario=\(scenario)", method: .post,
        headers: [.contentType: "application/octet-stream"], body: .init(bytes: [0, 0xff, 0x80]))
      #expect(response.status == expectedStatus)
      let state = await orders.uploadProgress(uploadId: scenario)
      #expect(state.attempts == expectedAttempts && state.bytesRead == 3 && state.active == 0)
      if expectedStatus == .serviceUnavailable {
        let problem = try JSONDecoder().decode(OrderBusyProblem.self, from: Data(response.body.readableBytesView))
        #expect(problem.detail == "failed after reading")
      }
    }
    let wrong = try await client.execute(uri: "/stream-uploads/media?scenario=ok", method: .post, headers: [.contentType: "text/plain"])
    #expect(wrong.status == .unsupportedMediaType)
    #expect(await orders.uploadProgress(uploadId: "media").attempts == 0)
  }
}

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientStreamsUploadIncrementally() async throws {
    try await withOrdersServer { url in
      let transport = URLSessionTransport(baseURL: .init(format: url))
      defer { transport.close() }
      let client = OrdersClient.API(transport: transport)
      let id = UUID().uuidString
      let (chunks, input) = AsyncStream<Data>.makeStream()
      let upload = Task { try await client.streamUpload(uploadId: id, scenario: "retry-before-read", body: .bytes { chunks }).execute() }
      defer { input.finish(); upload.cancel() }
      let prefix = Data(repeating: 0xff, count: 256 * 1024)
      input.yield(prefix)
      let deadline = ContinuousClock.now.advanced(by: .seconds(5))
      while true {
        let state = try await client.uploadProgress(uploadId: id).execute()
        if state.bytesRead > 0 {
          #expect(state.active == 1 && state.attempts == 2)
          break
        }
        guard ContinuousClock.now < deadline else { throw StreamFailure.timedOut }
        try await Task.sleep(for: .milliseconds(20))
      }
      let suffix = Data([0, 1, 0x80, 0xfe])
      input.yield(suffix)
      input.finish()
      let receipt = try await upload.value
      #expect(receipt.size == prefix.count + suffix.count)
      #expect(receipt.checksum == "d1025f72d0d29d0")
      let done = try await client.uploadProgress(uploadId: id).execute()
      #expect(done.active == 0 && done.attempts == 2 && done.bytesRead == receipt.size)

      let failedID = UUID().uuidString
      let small = StreamingBody(stream: { InputStream(data: suffix) })
      do {
        _ = try await client.streamUpload(uploadId: failedID, scenario: "fail-after-read", body: small).execute()
        Issue.record("A consumed upload unexpectedly succeeded")
      } catch let problem as OrderBusyProblem {
        #expect(problem.status == 503 && problem.detail == "failed after reading")
      }
      let failed = try await client.uploadProgress(uploadId: failedID).execute()
      #expect(failed.attempts == 1 && failed.active == 0)

      let oversizeID = UUID().uuidString
      let oversize = StreamingBody(stream: { InputStream(data: Data(repeating: 0, count: 2 * 1024 * 1024 + 1)) })
      do {
        _ = try await client.streamUpload(uploadId: oversizeID, scenario: "ok", body: oversize).execute()
        Issue.record("The server accepted an oversized upload")
      } catch let problem as HTTP.StatusProblem {
        #expect(problem.status == 413)
      }
    }
  }
#endif
