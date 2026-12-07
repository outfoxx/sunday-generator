import Foundation
import Hummingbird
import HummingbirdTesting
import OrdersFixture
import OrdersModels
import Testing

@Test func asyncAPIStreamsOnTheWire() async throws {
  let router = Router()
  AsyncAPIFeeds.register(on: router)
  try await Application(router: router).test(.ahc(.http)) { client in
    let cursor = try #require(HTTPFields.Element.Name("Last-Event-ID"))
    func records<Event: Decodable>(at uri: String, as type: Event.Type) async throws -> [Event] {
      let response = try await client.execute(uri: uri, method: .get, headers: [
        .accept: "text/event-stream", .connection: "close", cursor: "cursor-9",
      ])
      try #require(response.status == .ok)
      #expect(response.headers[.contentType] == "text/event-stream")
      let frames = String(decoding: response.body.readableBytesView, as: UTF8.self).components(separatedBy: "\n\n")
      try #require(frames.last == "")
      return try frames.dropLast().map { frame in
        try #require(frame.hasPrefix("data: "))
        return try JSONDecoder().decode(type, from: Data(frame.dropFirst(6).utf8))
      }
    }
    #expect(try await records(at: "/stock/counts", as: ItemCount.self).map(\.count) == [7, 12])
    #expect(try await records(at: "/stock/revisions", as: StockRevision.self).map(\.revision) == ["before", "after"])
    #expect(try await records(at: "/events?subscriberId=wire", as: ProjectEvent.self).map(\.projectId) == ["wire", "cursor-9"])
    let missingQuery = try await client.execute(uri: "/events", method: .get)
    #expect(missingQuery.status == .badRequest)
    for path in ["/broker/events", "/internal/audit"] {
      let broker = try await client.execute(uri: path, method: .get)
      #expect(broker.status == .notFound)
    }
  }
}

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
