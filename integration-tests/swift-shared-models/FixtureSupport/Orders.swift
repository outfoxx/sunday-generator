import Foundation
import OrdersModels
import OrdersServer
import SundayHummingbird

package actor Orders: APIDelegate {
  package init() {}

  package private(set) var parameterCalls = 0
  package private(set) var ids: [Int] = []

  private var downloadGates: [String: AsyncStream<Void>.Continuation] = [:]
  private var downloadStates: [String: String] = [:]

  package func downloadState(downloadId: String) -> String { downloadStates[downloadId] ?? "unopened" }

  package func releaseDownload(downloadId: String) { downloadGates[downloadId]?.finish() }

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

  package func streamDownload(downloadId: String) -> SundayDownloadBody {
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

  package func uploadProgress(uploadId: String) -> UploadProgress {
    let upload = uploads[uploadId] ?? Upload()
    return .init(attempts: upload.attempts, bytesRead: upload.bytesRead, active: upload.active)
  }

  package func streamUpload(uploadId: String, scenario: String, body: SundayUploadBody) async throws -> UploadReceipt {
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

  private var breakerCounts: [String: Int] = [:]

  package func collectPathFields(labels: [String], codes: [Int]) -> [String] { labels + codes.map(String.init) }

  package func collectFields(ids: [Int], labels: [String], words: [String], filter: FieldFilter) -> [String] {
    ids.map(String.init) + labels + words + [filter.name, String(filter.count)]
  }

  package func submitEntity(copies: Int, body: Order?) throws -> Order {
    try body ?? Order(quantity: copies)
  }

  package func readOrderForm() throws -> OrderForm {
    try OrderForm(quantity: 6, note: "007 + &", labels: ["1", "true"])
  }

  package func submitOrderForm(body: OrderForm) -> OrderForm { body }

  package func uploadOrderFile(body: OrderUpload) -> OrderUpload { body }

  package func clearBytes() {}

  package func echoImageType(contentType: String, body: Data) -> String { "\(contentType) \(body.count)" }

  package func echoBytes(body: Data) -> Data { body }

  package func breakerCalls(attemptId: String) -> Int { breakerCounts[attemptId] ?? 0 }

  package func breakerOrder(attemptId: String, outcome: String) throws -> Order {
    breakerCounts[attemptId, default: 0] += 1
    switch outcome {
    case "busy": throw OrderBusyProblem()
    case "missing": throw try MissingOrderProblem()
    default: return try Order(quantity: 4)
    }
  }

  package func independentOrder(attemptId: String) throws -> Order { try Order(quantity: 8) }

  private var limitedCalls: [String: Int] = [:]

  package func limitedOrder(attemptId: String, busy: Bool) throws -> Order {
    limitedCalls[attemptId, default: 0] += 1
    if busy { throw OrderBusyProblem() }
    return try Order(quantity: 4)
  }

  package func submitLimitedOrder(attemptId: String) throws -> Order {
    limitedCalls[attemptId, default: 0] += 1
    return try Order(quantity: 8)
  }

  package func readLimitedOrderCalls(attemptId: String) -> Int { limitedCalls[attemptId] ?? 0 }

  private var retryCounts: [String: Int] = [:]

  package func retryAttempts(attemptId: String) -> Int { retryCounts[attemptId] ?? 0 }

  package func retryOrder(attemptId: String, body: Order) async throws -> Order {
    retryCounts[attemptId, default: 0] += 1
    let attempt = retryCounts[attemptId]!
    switch body.note {
    case "abort": throw try MissingOrderProblem()
    case "exhaust": throw OrderBusyProblem(detail: "attempt \(attempt)")
    case "recover" where attempt < 3: throw OrderBusyProblem()
    case "timeout" where attempt == 1: try await Task.sleep(for: .seconds(3))
    default: break
    }
    return body
  }

  private struct Attempt {
    var active = 0
    var cancelled = 0
    var completed = 0
  }

  private var attempts: [String: Attempt] = [:]

  package func attemptOrder(attemptId: String, slow: Bool) async throws -> Order {
    attempts[attemptId, default: Attempt()].active += 1
    defer { attempts[attemptId]?.active -= 1 }
    if slow {
      do { try await Task.sleep(for: .seconds(2)) } catch is CancellationError {
        attempts[attemptId]?.cancelled += 1
        throw CancellationError()
      }
    }
    attempts[attemptId]?.completed += 1
    return try Order(quantity: 4)
  }

  package func timeoutActivity(attemptId: String) async throws -> TimeoutActivity {
    let attempt = attempts[attemptId] ?? Attempt()
    // Exceed the inherited deadline to exercise this operation's explicit disable.
    try await Task.sleep(for: .milliseconds(200))
    return .init(active: attempt.active, cancelled: attempt.cancelled, completed: attempt.completed)
  }

  package func inspectParameters(
    search: String, page: Int, active: Bool?, tag: [String]?, sort: [String]?,
    xRequestId: String, xWeights: [Int]?, sessionId: String, visits: Int?
  ) -> ReceivedParameters {
    parameterCalls += 1
    return ReceivedParameters(search: search, page: page, active: active, tag: tag, sort: sort,
                              requestId: xRequestId, weights: xWeights, sessionId: sessionId, visits: visits)
  }

  package func createOrder(body: Order) throws -> OrdersServer.API.CreateOrderResponse {
    if body.note == "unchanged" { return .noContent }
    if body.note == "missing" { return .notFound(body: try MissingOrderProblem(), xParentId: body.quantity) }
    let location = URL(string: "/orders/\(body.quantity)")!
    return .created(body: try body.withNote(note: "created"), location: location,
                    xRevision: body.note == nil ? nil : 1, xTags: ["new", "order"])
  }

  package func watchOrders(limit: Int?) -> AsyncThrowingStream<SundayEventStream.Frame<Order>, any Error> {
    let feed = OrderFeed(limit: limit)
    return AsyncThrowingStream(unfolding: { try await feed.next().map { .event($0) } })
  }

  private final class Subscription {
    var observers: [UUID: (updates: AsyncStream<Void>.Continuation, producer: Task<Void, Never>)] = [:]
    var opened = 0
    var produced = 0
  }

  private var subscriptions: [String: Subscription] = [:]

  package func subscribeOrders(subscriptionId: String) -> AsyncThrowingStream<SundayEventStream.Frame<Order>, any Error> {
    let token = UUID()
    let (updates, observer) = AsyncStream<Void>.makeStream()
    let subscription = subscriptions[subscriptionId] ?? Subscription()
    subscriptions[subscriptionId] = subscription
    subscription.opened += 1
    observer.yield(())

    let (frames, continuation) = AsyncThrowingStream<SundayEventStream.Frame<Order>, any Error>.makeStream()
    let producer = Task { await produceUpdates(updates, for: subscription, token: token, into: continuation) }
    subscription.observers[token] = (observer, producer)
    continuation.onTermination = { _ in producer.cancel() }
    return frames
  }

  private func produceUpdates(
    _ updates: AsyncStream<Void>, for subscription: Subscription, token: UUID,
    into continuation: AsyncThrowingStream<SundayEventStream.Frame<Order>, any Error>.Continuation
  ) async {
    defer {
      subscription.observers.removeValue(forKey: token)?.updates.finish()
      continuation.finish()
    }
    do {
      for await _ in updates {
        try Task.checkCancellation()
        subscription.produced += 1
        continuation.yield(.event(try Order(quantity: subscription.produced * 2), retryMilliseconds: 1200))
      }
    } catch {
      continuation.finish(throwing: error)
    }
  }

  package func publishOrderUpdate(subscriptionId: String) {
    guard let subscription = subscriptions[subscriptionId] else { return }
    for observer in subscription.observers.values { observer.updates.yield(()) }
  }

  package func cancelOrderSubscription(subscriptionId: String) async -> SubscriptionActivity {
    if let subscription = subscriptions[subscriptionId] {
      let producers = subscription.observers.values.map(\.producer)
      for producer in producers { producer.cancel() }
      for producer in producers { await producer.value }
    }
    return getSubscriptionActivity(subscriptionId: subscriptionId)
  }

  package func getSubscriptionActivity(subscriptionId: String) -> SubscriptionActivity {
    let subscription = subscriptions[subscriptionId] ?? Subscription()
    return SubscriptionActivity(opened: subscription.opened, active: subscription.observers.count, produced: subscription.produced)
  }

  package func resumeOrders(lastEventID: String?) throws -> AsyncThrowingStream<SundayEventStream.Frame<Order>, any Error> {
    let (stream, continuation) = AsyncThrowingStream<SundayEventStream.Frame<Order>, any Error>.makeStream()
    defer { continuation.finish() }
    switch lastEventID {
    case "start":
      continuation.yield(.heartbeat("ready\r\nid: ignored\rretry: 0"))
      continuation.yield(.event(try Order(quantity: 2, note: "first"), id: "orders/19:1", retryMilliseconds: 1200))
      continuation.yield(.heartbeat("waiting"))
    case "orders/19:1":
      continuation.yield(.event(try Order(quantity: 4, note: "resumed"), id: "", retryMilliseconds: 0))
    case nil:
      continuation.yield(.event(try Order(quantity: 6, note: "cursor cleared")))
    default:
      break
    }
    return stream
  }

  package func watchOrderChanges() -> AsyncThrowingStream<SundayEventStream.Frame<OrdersServer.API.WatchOrderChangesEvent>, any Error> {
    AsyncThrowingStream { continuation in
      continuation.yield(.event(.orderPlaced(OrderPlaced(orderId: 19, quantity: 4)), id: "placed-19"))
      continuation.yield(.heartbeat("still here"))
      continuation.yield(.retry(milliseconds: 750))
      continuation.yield(.event(.orderCancelled(OrderCancelled(orderId: 19, reason: "duplicate"))))
      continuation.finish()
    }
  }

  private actor OrderFeed {
    let limit: Int?
    var sent = 0

    init(limit: Int?) { self.limit = limit }

    func next() async throws -> Order? {
      if let limit, sent >= limit { return nil }
      try await Task.sleep(for: .milliseconds(30))
      sent += 1
      return try Order(quantity: sent * 2, note: "order \(sent)\n発送")
    }
  }

  package func getOrder() throws -> Order { try Order(quantity: 2) }
  package func patchOrder(body: OrderPatch) {}

  package func putOrder(orderId: Int, body: OrdersModels.Order) throws -> OrdersModels.Order {
    ids.append(orderId)
    guard orderId != 404 else { throw try MissingOrderProblem() }
    return try body.withNote(note: "received-\(orderId)")
  }
}
