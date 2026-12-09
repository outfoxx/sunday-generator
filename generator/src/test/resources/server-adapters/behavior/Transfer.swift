import Foundation
import SundayGenTest
import Hummingbird
import Testing
import SundayHummingbird

private actor Transfers: TransferAPIDelegate, DownloadAPIDelegate {
  private var downloadGates: [String: AsyncStream<Void>.Continuation] = [:]
  private var downloadStates: [String: String] = [:]

  func downloadState(downloadId: String) -> String { downloadStates[downloadId] ?? "unopened" }

  func releaseDownload(downloadId: String) { downloadGates[downloadId]?.finish() }

  private func startDownload(_ id: String) -> AsyncStream<Void> {
    let (gate, continuation) = AsyncStream<Void>.makeStream()
    downloadGates[id] = continuation
    downloadStates[id] = "waiting"
    return gate
  }

  private func finishDownload(_ id: String, state: String) {
    downloadGates.removeValue(forKey: id)?.finish()
    downloadStates[id] = state
  }

  func streamDownload(downloadId: String) -> SundayDownloadBody {
    SundayDownloadBody { write in
      let gate = await self.startDownload(downloadId)
      do {
        try await write(Data([0, 0xff, 0x80]))
        for await _ in gate {}
        try Task.checkCancellation()
        try await write(Data([13, 10, 0xfe]))
        await self.finishDownload(downloadId, state: "completed")
      } catch {
        await self.finishDownload(downloadId, state: Task.isCancelled ? "cancelled" : "failed")
        throw error
      }
    }
  }

  private struct Upload {
    var attempts = 0
    var bytesRead = 0
    var active = 0
  }
  private var uploads: [String: Upload] = [:]

  func uploadProgress(uploadId: String) -> UploadProgress {
    let upload = uploads[uploadId] ?? Upload()
    return .init(attempts: upload.attempts, bytesRead: upload.bytesRead, active: upload.active)
  }

  func streamUpload(uploadId: String, scenario: String, body: SundayUploadBody) async throws -> UploadReceipt {
    uploads[uploadId, default: Upload()].attempts += 1
    uploads[uploadId, default: Upload()].active += 1
    defer { uploads[uploadId]?.active -= 1 }
    if scenario == "retry-before-read", uploads[uploadId]?.attempts == 1 { throw OrderBusyProblem() }
    var size = 0
    var checksum: UInt64 = 0xcbf29ce484222325
    if scenario != "ignore-body" {
      for try await chunk in body {
        size += chunk.count
        uploads[uploadId]?.bytesRead += chunk.count
        for byte in chunk { checksum = (checksum ^ UInt64(byte)) &* 0x100000001b3 }
        if scenario == "fail-after-read" { throw OrderBusyProblem(detail: "failed after reading") }
      }
    }
    return .init(size: size, checksum: String(checksum, radix: 16))
  }

}

@Test func sharedTransfers() async throws {
  let router = Router()
  let transfers = Transfers()
  TransferAPI.register(on: router, delegate: transfers)
  DownloadAPI.register(on: router, delegate: transfers)
  let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
  try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
  defer { try? FileManager.default.removeItem(at: directory) }
  for name in ["north", "south"] { try Data(name.utf8).write(to: directory.appendingPathComponent(name)) }
  try PrivateDownloadAPI.register(on: router, delegate: PrivateDownloads(directory: directory), security: PrivateDownloads.security)
  try await checkWire(router, suite: "transfer")
}

private actor PrivateDownloads: PrivateDownloadAPIDelegate {
  static let security = SundayBearerSecurity(validators: ["orderReaders": { token in
    switch token {
    case "reader": .init(subject: "reader-17", permissions: ["orders:read"], claims: ["file": "north"])
    case "other-reader": .init(subject: "reader-19", permissions: ["orders:read"], claims: ["file": "south"])
    case "writer": .init(subject: "writer-18", permissions: ["orders:write"])
    default: nil
    }
  }])

  let directory: URL
  init(directory: URL) { self.directory = directory }

  private struct Transfer {
    var attempts = 0
    var opened = 0
    var gate: AsyncStream<Void>.Continuation?
    var outcome = "unopened"
    var owner: String?
  }
  private var downloads: [String: Transfer] = [:]

  func protectedDownloadActivity(downloadId: String) -> ProtectedDownloadActivity {
    let transfer = downloads[downloadId] ?? Transfer()
    return .init(attempts: transfer.attempts, opened: transfer.opened, active: transfer.gate == nil ? 0 : 1,
                 outcome: transfer.outcome)
  }

  func resumeProtectedDownload(downloadId: String) {
    guard let subject = SundaySecurity.Identity.current?.subject, downloads[downloadId]?.owner == subject else { return }
    downloads[downloadId]?.gate?.finish()
  }

  private func openedFile(_ id: String) -> AsyncStream<Void> {
    let (gate, continuation) = AsyncStream<Void>.makeStream()
    downloads[id]?.opened += 1
    downloads[id]?.gate = continuation
    downloads[id]?.outcome = "waiting"
    return gate
  }

  private func closedFile(_ id: String, outcome: String) {
    downloads[id]?.gate?.finish()
    downloads[id]?.gate = nil
    downloads[id]?.outcome = outcome
  }

  private enum FileFailure: Error { case identity, interrupted }

  func downloadProtectedFile(downloadId: String, scenario: String) throws -> SundayDownloadBody {
    downloads[downloadId, default: Transfer()].attempts += 1
    guard let subject = SundaySecurity.Identity.current?.subject else { throw FileFailure.identity }
    downloads[downloadId]?.owner = subject
    if scenario == "retry-before", downloads[downloadId]?.attempts == 1 { throw FileFailure.interrupted }
    return SundayDownloadBody(contentLength: 5) { write in
      guard let identity = SundaySecurity.Identity.current, identity.subject == subject,
            let name = identity.claims["file"]
      else { throw FileFailure.identity }
      let file = try FileHandle(forReadingFrom: self.directory.appendingPathComponent(name))
      let gate = await self.openedFile(downloadId)
      do {
        try await write(try file.read(upToCount: 2) ?? Data())
        for await _ in gate {}
        try Task.checkCancellation()
        guard SundaySecurity.Identity.current?.subject == subject else { throw FileFailure.identity }
        if scenario == "fail-after" { throw FileFailure.interrupted }
        try await write(try file.readToEnd() ?? Data())
      } catch {
        try file.close()
        await self.closedFile(downloadId, outcome: Task.isCancelled ? "cancelled" : "failed")
        throw error
      }
      try file.close()
      await self.closedFile(downloadId, outcome: "completed")
    }
  }
}
