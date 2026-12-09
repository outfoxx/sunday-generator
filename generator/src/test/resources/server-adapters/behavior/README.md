# Shared server behavior tests

These tests generate server routes and drive them over HTTP. The Kotlin and Python generator partitions and the Quarkus integration project use their existing test infrastructure. Hummingbird uses the Swift generator partition.

| Behavior | Hummingbird | Quarkus | Litestar |
| --- | --- | --- | --- |
| UUID parameters validate their wire spelling before conversion, including optional values and header defaults | Yes | Yes | Yes |
| Typed and discriminated events, AsyncAPI 2 and 3 HTTP channels, composed subscriptions and broker route exclusion | Yes | Yes | Yes |
| First event before completion, cleanup on client disconnect, server-initiated EOF | Yes | Yes | Yes |
| Event IDs, retry delays, comment heartbeats, resume cursor and raw frames | Yes | Yes | Typed events only |
| Incremental binary uploads, size and media type limits, disconnect cleanup, retry before consumption | Yes | Yes | Buffered body |
| Incremental downloads, caller identity, rejection before production, cleanup and failure after the first chunk | Yes | Buffered body | Buffered body |
| Timeout cancellation, retry selection and exhaustion, shared quotas, breaker failure classification and recovery | Yes | Yes | Server policies unsupported |
| Pluggable store outage and sharing between independently registered routers | Yes | Framework-managed policies | — |

[wire.py](wire.py) runs the HTTP assertions and [upload.py](upload.py) controls request framing and disconnects. [feeds.sources](feeds.sources) lists the inputs for the shared typed feed tests. Each application supplies delegates with observable progress, cancellation and attempt counts. Native envelope and raw-frame tests also exercise their respective response types.

For fault tolerance the probes check delegate admission and cancellation independently of the response status. Hummingbird supplies HTTP Problems for timeout (504), throttling (429) and open circuits (503). Quarkus maps the corresponding SmallRye exceptions to 500 by default. The shared rolling-window test fills two permits and checks recovery. Hummingbird also checks recovery with one rolling permit. SmallRye 6.11.2 failed to admit a request after expiry with a single rolling permit in local testing.

Run each suite from the repository root:

```sh
./gradlew :generator:test --tests '*SwiftServerAdapterTest'
./gradlew :generator:test --tests '*PythonServerBehaviorTest'
./gradlew :integration-tests:quarkus:test --tests '*ServerBehaviorTest' --tests '*SseServerResponseModeTest'
```

The [Orders integration fixture](../../../../../../integration-tests/swift-shared-models/) still exercises generated Swift client decoding, reconnect timing, cross-platform interoperability and SwiftPM packaging.
