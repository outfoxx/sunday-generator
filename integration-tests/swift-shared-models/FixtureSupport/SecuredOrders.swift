import Foundation
import OrdersModels
import OrdersServer
import SundayHummingbird

package actor SecuredOrders: CatalogSecuredAPIDelegate, ProtectedSecuredAPIDelegate {
  package static let security = SundayBearerSecurity(validators: ["orderReaders": { token in
    switch token {
    case "reader": .init(subject: "reader-17", permissions: ["orders:read"], claims: ["file": "north"])
    case "other-reader": .init(subject: "reader-19", permissions: ["orders:read"], claims: ["file": "south"])
    case "writer": .init(subject: "writer-18", permissions: ["orders:write"])
    default: nil
    }
  }])

  package init() {}

  package private(set) var reads = 0
  package private(set) var publicReads = 0

  private struct Transfer {
    var attempts = 0
    var opened = 0
    var gate: AsyncStream<Void>.Continuation?
    var outcome = "unopened"
    var owner: String?
  }
  private var downloads: [String: Transfer] = [:]

  package func protectedDownloadActivity(downloadId: String) -> ProtectedDownloadActivity {
    let transfer = downloads[downloadId] ?? Transfer()
    return .init(attempts: transfer.attempts, opened: transfer.opened, active: transfer.gate == nil ? 0 : 1,
                 outcome: transfer.outcome)
  }

  package func resumeProtectedDownload(downloadId: String) {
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

  package func downloadProtectedFile(downloadId: String, scenario: String) throws -> SundayDownloadBody {
    downloads[downloadId, default: Transfer()].attempts += 1
    guard let subject = SundaySecurity.Identity.current?.subject else { throw FileFailure.identity }
    downloads[downloadId]?.owner = subject
    if scenario == "retry-before", downloads[downloadId]?.attempts == 1 { throw FileFailure.interrupted }
    return SundayDownloadBody(contentLength: 4) { write in
      guard let identity = SundaySecurity.Identity.current, identity.subject == subject,
            let name = identity.claims["file"],
            let url = Bundle.module.url(forResource: name, withExtension: "bin", subdirectory: "Downloads")
      else { throw FileFailure.identity }
      let file = try FileHandle(forReadingFrom: url)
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

  package func readOrder(orderId: Int) throws -> Order {
    reads += 1
    return try Order(quantity: orderId, note: SundayBearerSecurity.Identity.current?.subject)
  }

  package func publicOrder() throws -> Order {
    publicReads += 1
    return try Order(quantity: 2, note: SundayBearerSecurity.Identity.current?.subject)
  }
}
