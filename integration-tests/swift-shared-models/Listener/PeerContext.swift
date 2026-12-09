import Foundation
import Hummingbird
import NIOCore
import NIOSSL
import SundayHummingbird

/// Used exclusively on the listener that requires a CA-verified client certificate.
struct PeerContext: SundayMutualTLSContext {
  var coreContext: CoreRequestContextStorage
  private let channel: any Channel

  init(source: ApplicationRequestContextSource) {
    coreContext = .init(source: source)
    channel = source.channel
  }

  var verifiedPeerCertificate: Data? {
    get async throws {
      try await channel.nioSSL_peerCertificate().get().map { Data(try $0.toDERBytes()) }
    }
  }
}
