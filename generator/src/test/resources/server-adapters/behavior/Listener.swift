import Foundation
import Hummingbird
import HummingbirdTesting
import Testing

/// Runs the same HTTP client against each generated server on an ephemeral loopback port.
func checkWire(_ router: Router<BasicRequestContext>, suite: String) async throws {
  try await Application(router: router).test(.ahc(.http)) { client in
    let port = try #require(client.port)
    let script = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
      .deletingLastPathComponent().appendingPathComponent("wire.py")
    let process = Process()
    process.executableURL = URL(fileURLWithPath: "/usr/bin/env")
    process.arguments = ["python3", "-B", script.path, "http://localhost:\(port)", suite]
    try process.run()
    await Task.detached { process.waitUntilExit() }.value
    #expect(process.terminationStatus == 0)
  }
}
