# Shared Orders client and Hummingbird server

Hummingbird runs in the regular Swift generator test partition. Hummingbird,
Quarkus, and Litestar compile the shared server contracts and execute the HTTP
cases in [users-http.json](../../generator/src/test/resources/server-adapters/users-http.json).
The [shared server behavior suite](../../generator/src/test/resources/server-adapters/behavior/)
exercises SSE, binary streaming, and fault tolerance in the regular test partitions.

Use Orders to exercise the generated Swift client, the SwiftPM traits, and the
Linux and macOS listeners together. The fixture pins the runtime in
[sunday-swift.rev](sunday-swift.rev). It compares CLI and Gradle output, builds
the server with the `HummingbirdServer` trait, and builds a separate consumer
with default traits. Run from a clean generator checkout with space for sibling
`sunday-swift`, `consumer`, and `client-only` directories:

```sh
git clone --no-checkout https://github.com/outfoxx/sunday-swift.git ../sunday-swift
git -C ../sunday-swift checkout --detach "$(cat integration-tests/swift-shared-models/sunday-swift.rev)"
integration-tests/swift-shared-models/ci-generate.sh
integration-tests/swift-shared-models/ci-test.sh
```

On macOS, run `python3 integration-tests/swift-shared-models/ci-client.py` to
start fresh regular and raw listeners and run the generated-client tests. To exercise a Linux server from that same macOS
client, run the preceding build steps on Linux with the same generator and runtime
revisions. From the Linux generator checkout, package its listener and resources:

```sh
bin=$(cd ../consumer && swift build --show-bin-path)
tar -C "$bin" -czf linux-listener.tar.gz OrdersListener SharedModelsFixture_OrdersFixture.bundle
```

Transfer the archive to the macOS checkout. With Docker running, execute:

```sh
mkdir linux-listener
tar -C linux-listener -xzf linux-listener.tar.gz
python3 integration-tests/swift-shared-models/ci-client.py --linux-bundle linux-listener
```

Use the same architecture and Swift Linux image for building and running the
listener. The client script defaults to `swift:6.4.2` and accepts `--image`.

For interactive fixture development, build the CLI with `./gradlew :cli:installDist`
and generate a SwiftPM consumer alongside your `sunday-swift` checkout:

```sh
integration-tests/swift-shared-models/generate.sh /path/to/work/consumer
swift test --package-path /path/to/work/consumer
```

The fixture generates `OrdersModels` once. The services-only client and server
both import that target. The application supplies the delegate and mounts it
using `OrdersServer.API.register(on:delegate:)`. On macOS a generated Sunday
client sends a shared `Order` to `PUT /orders/{orderId}` over HTTP, receives
the delegate's updated order, and catches a typed `MissingOrderProblem`.
Both platforms exercise the live route, malformed input, and the model suite.
The generated client test uses the Apple-only Sunday transport.

`GET /orders/parameters` echoes the delegate's typed query, header and cookie
arguments. The tests cover reserved characters, Unicode cookies, repeated and
comma-delimited lists, required fields, absent values and a server-side default.
Malformed or missing parameters return 400 before the delegate is invoked.

`POST /orders` returns a shared `Order` with status 201 and a required
`Location` of type `URL`. The generated client uses `.response()` to read the
status, relative location, and decoded order. The same delegate can return a
bodyless 204 or a 404 Problem with a required integer response header.

`GET /orders/events` streams shared `Order` values. Supplying `limit=3` lets the
wire test read a finite response and check its SSE records. The generated-client
test omits the limit and consumes three updates while the server is still producing.

The composed RAML operation `GET /orders/changes` emits `order.placed` and
`order.cancelled`. Native route tests inspect the SSE field names, and the
generated-client test checks both concrete `OrdersModels` types and their fields.

Three more routes exercise the HTTP AsyncAPI frontends in their default typed SSE mode.
An AsyncAPI 2.6 subscription serves `ItemCount` at `/stock/counts`, and an AsyncAPI 3.0
receive operation serves `StockRevision` at `/stock/revisions`. At `/events`, OpenAPI supplies
the required `subscriberId` query parameter and optional `Last-Event-ID` header. AsyncAPI
supplies the `ProjectEvent` payload. The delegate echoes both inputs in successive events.
The native wire test checks the status, media type and records for each route.
Run the generated client against a Linux listener from the macOS consumer with

```sh
SUNDAY_ORDERS_TEST_URL=http://127.0.0.1:8817 swift test --filter generatedClientConsumesAsyncAPIStreams
```

The Orders server is generated with `-sse-response-mode outbound-event`.
`GET /orders/resumable` accepts a `Last-Event-ID` and sends a multiline heartbeat,
an order with an ID and a 1200 ms retry delay, then a comment-only heartbeat.
The generated-client test observes three HTTP requests, checking the caller-supplied
cursor, the server-issued cursor, and its removal after an empty ID. It also
checks the reconnect delay and the three decoded order payloads.

The cancellation test subscribes to `GET /orders/subscriptions/{subscriptionId}`,
receives two orders, then cancels its consumer task while the feed is idle.
It queries the delegate's activity over the same live transport to verify the
producer exited and removed its observer. Publishing again leaves the produced
count at two.

The reverse-direction test calls `DELETE /orders/subscriptions/{subscriptionId}`
after receiving the initial order. The delegate cancels the idle producer and
acknowledges after its cleanup finishes. The test observes the original
URLSession task completing successfully, then consumes the next order on the
same generated Swift stream after Sunday reconnects. Its timing output bounds
cancellation-to-completion using DELETE dispatch and acknowledgement on the
client clock. It separately measures completion-to-reconnect at the request
adapter against the advertised 1200 ms retry.

To run the same generated files on Linux from macOS, use the absolute
checkout paths in the bind mounts below.

```sh
docker run --rm \
  --mount type=bind,source=/path/to/work/consumer,target=/work/consumer,readonly \
  --mount type=bind,source=/path/to/work/sunday-swift,target=/work/sunday-swift,readonly \
  --workdir /work/consumer swift:6.4.2 swift test --scratch-path /tmp/build
```

To repeat the generated-client check against the Linux server, use the same Docker
mounts and working directory as above, add `-p 127.0.0.1:8817:8817` before the
image name, and run `swift run --scratch-path /tmp/build OrdersListener` in the
container. Once the listener starts, run this from macOS:

```sh
SUNDAY_ORDERS_TEST_URL=http://127.0.0.1:8817 \
  swift test --package-path /path/to/work/consumer --filter 'generatedClient(ReceivesRetriedOrder|ReceivesServerTimeout|ReadsProtectedOrder|BindsParameters|ReceivesCreatedOrder|StreamsOrders|DecodesNamedOrderEvents|ResumesWithEventMetadata|CancelsOrderSubscription|DetectsServerCancellation)'
```

The same RAML operation is also generated with `-sse-response-mode raw`. Its
`RawAPIDelegate` yields byte chunks. The native wire test compares the complete
response body byte for byte, including custom fields, mixed line endings and a
UTF-8 character split between writes. The generated client decodes both event
types and reconnects with the last ID using the advertised retry cap. To test
against the raw Linux listener, start the container with `swift run --scratch-path /tmp/build
OrdersListener --raw`, then run this from macOS:

```sh
SUNDAY_RAW_ORDERS_TEST_URL=http://127.0.0.1:8817 \
  swift test --package-path /path/to/work/consumer --filter generatedClientDecodesRawOrderEvents
```

The companion Gradle fixture exercises standalone Swift generation.

```sh
./gradlew -p integration-tests/swift-shared-models sundayGenerate_ordersServer sundayGenerate_rawOrdersServer
```

### Security integration

The native suite checks ordered alternatives, the subject selected for an AND
group, permission isolation, and zero delegate calls on denial or backend
failure. The macOS `generatedClientUsesSecurityAlternatives` test runs against
a local listener or the address in `SUNDAY_ORDERS_TEST_URL`.

To run against OpenFGA, start a disposable OpenFGA instance and run
`python3 seed-openfga.py http://localhost:<port>`. It creates a store, pins a
model and grants `user:alice` the viewer relation on `order:4`. Start
`OrdersListener` with `SUNDAY_FGA_URL`, `SUNDAY_FGA_STORE` and
`SUNDAY_FGA_MODEL` set. For a containerized listener the URL must be reachable
from the container. Run the generated client test against that listener. It
expects a shared order for ID 4 and a relationship denial for ID 6.

For the TLS fixture, run `./test-peer.sh prepare /path/to/new-temp-dir`.
Start `OrdersListener` with `SUNDAY_ORDERS_TLS_DIR` pointing at that directory
and expose port 8818. Run `./test-peer.sh verify /path/to/new-temp-dir https://localhost:<port>`.
The script checks an authorized client, a CA-verified client without a mapped
identity, and handshake rejection for missing and untrusted certificates. Use a disposable
directory for the one-day fixture certificates and keys.


### Server timeout

The `deadline-test` server profile sets a 100,000,001 ns deadline on
`POST /deadlines/{attemptId}`. The slow delegate sleeps for two seconds,
records cancellation and releases its active attempt on exit. The native
wire test checks the 504 status and Problem body. The generated-client test
also reads the delegate counters through a second route with `timeout: false`
and runs a fast request on the same server. To target a running Linux listener
from the macOS consumer, run:

```sh
SUNDAY_ORDERS_TEST_URL=http://127.0.0.1:8817 swift test --filter generatedClientReceivesServerTimeout
```

### Server retries

`POST /retries/{attemptId}` reuses the decoded order across attempts. The
`deadline-test` profile allows two retries. The generated client verifies
recovery on the third call, a typed 503 with the final attempt's detail,
an aborting 404 after one call, and recovery after a per-attempt timeout.
It reads the delegate count after each request. The native wire test also
checks that invalid input reaches the delegate zero times.

```sh
SUNDAY_ORDERS_TEST_URL=http://127.0.0.1:8817 swift test --filter generatedClientReceivesRetriedOrder
```

### Server rate limiting

The native fixture registers two routers with separate connections to one test store.
The second router returns 429 for a GET admitted by the first, while POST has its own
quota. A store outage returns 503. The generated client also exercises the default
store, checks that a retry consumes a new admission, and recovers after the window.
Run the client against a Linux listener from macOS with:

```sh
SUNDAY_ORDERS_TEST_URL=http://127.0.0.1:8817 swift test --filter generatedClientReceivesRateLimit
```

### Server circuit breaker

The native wire test shares one breaker backend between two independently
registered routers. Two requests exhaust four attempts under retry, and an
open call on the second router consumes no rate-limit capacity. The generated
client test opens the breaker with a mix of typed failures and successes,
verifies the 503 Problem and delegate count, and receives orders through
both recovery probes and the closed circuit. To target a Linux listener:

```sh
SUNDAY_ORDERS_TEST_URL=http://127.0.0.1:8817 swift test --filter generatedClientObservesBreakerRecovery
```

### Multipart upload

`POST /entities/upload` echoes the shared `OrderUpload` received by the delegate.
The generated client sends a Unicode caption, repeated labels, and a binary attachment.
It checks the multipart framing and the returned bytes for both a nonempty file and
a zero-byte file. On macOS, run the same test against a running Linux listener with:

```sh
SUNDAY_ORDERS_TEST_URL=http://127.0.0.1:8817 swift test --filter generatedClientUploadsMultipart
```

### Raw streaming upload

`POST /stream-uploads/{uploadId}` consumes binary chunks. The generated-client test
holds the final chunk until a second connection observes the delegate reading the
prefix. The fixture checks the receipt and counts delegate invocations on failures
before and after the first read. From macOS, point the generated client at either
platform's listener. Run the wire checks against the same URL.

```sh
SUNDAY_ORDERS_TEST_URL=http://127.0.0.1:8817 swift test --filter generatedClientStreamsUploadIncrementally
python3 /path/to/generator/src/test/resources/server-adapters/behavior/upload.py http://127.0.0.1:8817
```

### Raw streaming download

`generatedClientStreamsAndCancelsDownloads` reads the binary prefix from a live
server before releasing its suffix through a separate request. A second download
cancels the client task at the same point. The test checks that the idle producer
observed cancellation and released its gate. Run against an in-process macOS
listener with the URL unset, or select a running Linux listener.

```sh
SUNDAY_ORDERS_TEST_URL=http://127.0.0.1:8817 swift test --filter generatedClientStreamsAndCancelsDownloads
```

### Protected streaming downloads

`generatedClientReceivesProtectedDownloads` holds two authenticated file producers
open together. Each selects its file from the caller's verified claims and checks
the subject again when resumed. The fixture counts delegate attempts and file opens,
and records completion, cancellation, or failure after closing the handle. It also
checks denial before delegation and a pre-response retry on the same route used
for the interrupted transfer.

```sh
SUNDAY_ORDERS_TEST_URL=http://127.0.0.1:8817 swift test --filter generatedClientReceivesProtectedDownloads
```
