import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import Testing

#if os(macOS)
  import OrdersClient
  import Sunday

  @Test func generatedClientConsumesAsyncAPIStreams() async throws {
    try await withOrdersServer { url in
      let transport = URLSessionTransport(baseURL: .init(format: url))
      defer { transport.close() }
      try await withThrowingTaskGroup(of: Void.self) { group in
        group.addTask {
          let counts = try await firstTwo(CountsStreamAPI(transport: transport).watchItemCounts())
          #expect(counts.map(\.count) == [7, 12])
          let revisions = try await firstTwo(RevisionsStreamAPI(transport: transport).watchRevisions())
          #expect(revisions.map(\.revision) == ["before", "after"])
          let subscriber = "west + east"
          let stream = EventsStreamAPI(transport: transport).streamProjectEvents(subscriberId: subscriber, lastEventID: "resume-42")
          let projects = try await firstTwo(stream)
          #expect(projects.map(\.projectId) == [subscriber, "resume-42"])
        }
        group.addTask {
          try await Task.sleep(for: .seconds(10))
          throw StreamFailure.timedOut
        }
        defer { group.cancelAll() }
        try await group.next()
      }
    }
  }

  private func firstTwo<Event>(_ stream: AsyncThrowingStream<Event, any Error>) async throws -> [Event] {
    var result: [Event] = []
    for try await event in stream.prefix(2) { result.append(event) }
    return result
  }
#endif
