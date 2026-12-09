import Foundation
import HummingbirdTesting
import SundayHummingbird
import Hummingbird
import SundayGenTest
import Testing

private actor Worker: WorkAPIDelegate {
  var counts: [String: Int] = [:]
  func calls(key: String) -> Int { counts[key, default: 0] }

  func retryWork(key: String, scenario: String) async throws -> Int {
    counts[key, default: 0] += 1
    if scenario == "timeout" {
      if counts[key] == 1 { try await Task.sleep(for: .seconds(10)) }
      return calls(key: key)
    }
    if scenario == "fast" { return calls(key: key) }
    if scenario == "abort" { throw RefusedProblem() }
    if scenario == "exhaust" || counts[key] != 3 { throw BusyProblem(detail: "attempt \(calls(key: key))") }
    return calls(key: key)
  }

  func timedWork(key: String, scenario: String) async throws -> Int {
    counts[key, default: 0] += 1
    if scenario == "slow" {
      do { try await Task.sleep(for: .seconds(10)) }
      catch is CancellationError { counts["cancelled", default: 0] += 1; throw CancellationError() }
    }
    return calls(key: key)
  }

  func limitedWork(key: String) -> Int {
    counts[key, default: 0] += 1
    return calls(key: key)
  }

  func independentQuota(key: String) -> Int { limitedWork(key: key) }
  func disabledQuota(key: String) -> Int { limitedWork(key: key) }
  func independentBreaker(key: String) -> Int { limitedWork(key: key) }

  func quotaWork(key: String) throws -> Int {
    counts[key, default: 0] += 1
    throw BusyProblem()
  }

  func guardedWork(key: String, scenario: String) throws -> Int {
    counts[key, default: 0] += 1
    if scenario == "skip" { throw RefusedProblem() }
    if scenario == "fail" { throw BusyProblem() }
    return calls(key: key)
  }
}

@Test func sharedPolicies() async throws {
  let router = Router()
  WorkAPI.register(on: router, delegate: Worker())
  try await checkWire(router, suite: "policies")
}

private actor DenyingLimiter: SundayRateLimitStore {
  private(set) var calls = 0
  func acquire(for key: SundayOperationKey, policy: SundayRateLimit) -> SundayRateLimit.Decision {
    calls += 1
    return .denied(retryAfter: .seconds(1))
  }
}

private struct BreakerConnection: SundayCircuitBreakerStore {
  let backend: SundayMemoryCircuitBreakerStore

  func acquire(for key: SundayOperationKey, settings: SundayCircuitBreaker.Settings) async throws -> String? {
    try await backend.acquire(for: key, settings: settings)
  }

  func record(_ outcome: SundayCircuitBreaker.Outcome, for key: SundayOperationKey, ticket: String) async {
    await backend.record(outcome, for: key, ticket: ticket)
  }
}

@Test func openCircuitSkipsTheLimiterAcrossRegistrations() async throws {
  let store = SundayMemoryCircuitBreakerStore()
  let limiter = DenyingLimiter()
  let first = Router(), second = Router()
  let worker = Worker()
  for router in [first, second] {
    WorkAPI.register(on: router, delegate: worker, rateLimitStore: limiter,
                     circuitBreakerStore: BreakerConnection(backend: store))
  }
  try await Application(router: first).test(.router) { client in
    for _ in 0..<2 {
      let response = try await client.execute(uri: "/behavior/breaker/first?scenario=ok", method: .get)
      #expect(response.status == .tooManyRequests)
    }
    #expect(await limiter.calls == 4)
  }
  try await Application(router: second).test(.router) { client in
    let response = try await client.execute(uri: "/behavior/breaker/second?scenario=ok", method: .get)
    #expect(response.status == .serviceUnavailable)
    #expect(await limiter.calls == 4)
    #expect(await worker.calls(key: "second") == 0)
  }
}

private struct StoreConnection: SundayRateLimitStore {
  let authority: SharedAuthority
  func acquire(for key: SundayRateLimit.Key, policy: SundayRateLimit) async throws -> SundayRateLimit.Decision {
    try await authority.acquire(key, policy: policy)
  }
}

private actor SharedAuthority {
  private var seen = Set<SundayRateLimit.Key>()
  private var offline = false

  func disconnect() { offline = true }

  func acquire(_ key: SundayRateLimit.Key, policy: SundayRateLimit) throws -> SundayRateLimit.Decision {
    struct Disconnected: Error {}
    if offline { throw Disconnected() }
    #expect(key.api == "craft" && key.path == "/behavior/limited/{key}")
    #expect(policy == SundayRateLimit(value: key.method == "POST" ? 1 : 2, window: .seconds(1), type: .rolling))
    return seen.insert(key).inserted ? .allowed : .denied(retryAfter: .milliseconds(1201))
  }
}

@Test func limiterSharesAdmissionAndPropagatesStoreOutage() async throws {
  let store = SharedAuthority()
  let worker = Worker()
  let first = Router(), second = Router()
  for router in [first, second] {
    WorkAPI.register(on: router, delegate: worker, rateLimitStore: StoreConnection(authority: store))
  }
  try await Application(router: first).test(.router) { client in
    let response = try await client.execute(uri: "/behavior/limited/a", method: .get)
    #expect(response.status == .ok)
  }
  try await Application(router: second).test(.router) { client in
    let response = try await client.execute(uri: "/behavior/limited/b", method: .get)
    #expect(response.status == .tooManyRequests)
    #expect(response.headers[.retryAfter] == "2")
    let independent = try await client.execute(uri: "/behavior/limited/b", method: .post)
    #expect(independent.status == .ok)
    await store.disconnect()
    let unavailable = try await client.execute(uri: "/behavior/limited/b", method: .get)
    #expect(unavailable.status == .serviceUnavailable)
    #expect(unavailable.headers[.retryAfter] == nil)
    let disabled = try await client.execute(uri: "/behavior/limited/b", method: .put)
    #expect(disabled.status == .ok)
    #expect(await worker.calls(key: "b") == 2)
  }
}
