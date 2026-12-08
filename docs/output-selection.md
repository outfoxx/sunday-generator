# Output selection

Output selection controls which generated declarations are written. All source
inputs and references are parsed and resolved normally, even when their generated
definitions are excluded. An excluded dependency must be provided by the consuming
build; selection does not install dependencies or replace schema types.

Selection applies category first, then owning document URI. Categories are
`models`, `services`, and `problems`. An empty category set means all categories;
an empty owner set means all documents. Omitting both preserves self-contained
output. A composed service matches any contributing owner and retains all its
operations. Selecting an owner does not add it to source inputs or load it.

Top-level Kotlin and Swift model declarations belong to the `models` category.
This includes operation-local types placed outside their service's package or
module, synthetic response unions, and their companions. A model artifact contains the interfaces
implemented by its concrete models. Service-only generation references those model
declarations without emitting them again. Their owning documents remain those of
the service, including every contributor to a composed service. Models nested
inside a service remain service output and are excluded with their containing type.

## CLI

Repeat `-category models`, `-category services`, or `-category problems` to select
categories. Repeat `-owner common.yaml` or `-owner https://example.org/common.yaml`
to select owners. The two options are independent.

An owner identifier without a URI scheme denotes a local filename. Relative
configuration filenames resolve against the working directory. Local files,
including `file:` URIs, are canonicalized using `Path` before conversion to an
absolute URI; symbolic links and equivalent relative spellings identify one file.

### Shared Swift models

Use `swift/sunday -use-sunday-core -category models -category problems` to emit
a portable models target for Linux and macOS. Set `swift.models.module` and
`swift.services.module` in the contract placement and generate services with
`-use-sunday-core -category services` in a separate output root. Both generations
must use the same contract and model options.

The models target depends on the `SundayCore` product of `sunday-swift` and the
products its schemas import. The client target depends on the models target and
`Sunday`. Use a runtime revision that provides `SundayCore` when enabling the
flag. This also enables the runtime encoders for delimited query arrays, operation
cookies, and multipart form bodies. Default generation retains the request bindings
available in `sunday-swift` 2.0.0-beta.20.

### Swift Hummingbird

For a server, set role-specific service modules under `swift.client.services` and
`swift.server.services`. Generate the server with `swift/hummingbird -category services`.
Its target imports the shared model module and uses the `SundayHummingbird` product
of `sunday-swift`. Enable the `HummingbirdServer` package trait for the server consumer. Each service provides an async throwing delegate protocol
and a static `register(on:delegate:)` method. Use `-aggregate-services` to register
several delegates together. Gradle users can select `TargetFramework.Hummingbird`
and `GenerationMode.Server`.

For HTTP-bound AsyncAPI operations, the route enforces the security declared on
the channel's HTTP server together with the operation requirements. If several
HTTP servers for one route require different credentials, generation fails because
that route has a single registration policy.

Protected routes take a `SundaySecurity` registry at registration. Bind each
server provider (the scheme name by default) to a typed validator. HTTP Basic
provides a username and password. HTTP bearer, OAuth2 and OpenID Connect provide
the access token. Header, query and cookie API keys provide the decoded key.
The application validates each credential and returns its authenticated subject,
permissions and verified claims. Return `nil` to reject a credential and throw
to propagate a provider failure. Existing `SundayBearerSecurity` registrations
remain source-compatible.

The server evaluates OpenAPI alternatives in order. Every scheme in a group
must authenticate, and its own identity must grant all its required permissions.
For each multi-scheme group, configure `subjects` with the scheme that identifies
the caller. That identity is available as `SundaySecurity.Identity.current`.
An incomplete group yields 401 and a fully authenticated group with insufficient
permissions yields 403 if no alternative succeeds. Registration checks all
bindings before mounting any route. The Swift client factory can supply managed
credentials while existing callers can still supply explicit wire parameters.

For mutual TLS, configure the listener to require and verify client certificates.
Use a request context conforming to `SundayMutualTLSContext` to supply the
verified leaf certificate from the connection. The application's `.mutualTLS`
provider maps its DER bytes to an identity.

For `x-sunday-zanzibar`, supply a `relationshipChecker` or bind
`SundayOpenFGA(...).check` to use a store and authorization model. The
generator binds the relation, object source, and user type. It evaluates ordered
verified claim names and the contract's principal fallback on the selected
identity. A public wire-security override still runs the relationship check.
A `SundayRelationshipContext` can supply an upstream identity or a named request
property. An explicit Zanzibar ignore skips the relationship check. OpenFGA Check
takes an exact relation. For a wildcard, supply a checker implementing the
application's relation expansion. [Security fixture](../integration-tests/swift-shared-models/README.md)

Generated Hummingbird delegates bind scalar query, header and cookie parameters
and lists of those scalars. Query and cookie parameters use form style, and
headers use simple style. Query lists accept repeated names and Sunday's
bracketed names. With `explode: false`, the reader splits comma-delimited query
and cookie lists before percent decoding. Optional fields reach the delegate as
`nil` or their declared default. Binding failures return HTTP 400. The Swift
client runtime must provide the operation-cookie and comma-delimited query helpers
when a contract uses those parameter forms.

For operations with multiple delegate responses or declared response headers, the
delegate returns an operation-specific enum. Each case carries the body and headers
declared for that status. Required headers are nonoptional, and passing `nil` for
an optional header omits it from the response. In the Orders fixture, the delegate
returns `.created(body:location:xRevision:xTags:)` for 201 or `.noContent` for 204.
Single-success operations without response headers keep their body or `Void`
return type. Declared Problems without response headers can still be thrown.

A string response declared as `text/plain` is written as UTF-8. If the operation
also offers JSON, the request's `Accept` header selects between raw text and a
JSON string.

For a typed `text/event-stream` response, the delegate returns
`AsyncThrowingStream<Element, any Error>`. The route validates each element and
writes it as a JSON SSE data record. The generated Swift client can consume the
shared element type with `for try await`. An error after streaming begins ends
the response body. Cancelling the task consuming the client stream closes its
connection. The Hummingbird route cancels iteration even while the delegate is
waiting for its next event. A delegate that starts its own producer task should
cancel that task from the stream continuation's `onTermination` handler and
release its subscription when the producer exits. Hummingbird closes the HTTP/1
connection when a monitored response finishes. A reconnect opens a new connection.

For a RAML operation marked `(sunday.eventStream): discriminated`, the server
delegate yields an operation-specific enum with one case per declared payload.
The route writes the model's discriminator value to the SSE `event` field (or its
Swift type name when the contract omits the value). The generated client uses that
field to select the concrete shared model for the JSON `data` field.

To emit event IDs, retry delays, or comment-only heartbeats, generate the server
with `swift/hummingbird -sse-response-mode outbound-event`, or set
`sseServerResponseMode` to `GeneratedSseServerResponseMode.OUTBOUND_EVENT` in
Gradle. Import `SundayHummingbird` in the delegate and yield
`SundayEventStream.Frame<Payload>` values. For example, a named stream can yield
`.event(.orderPlaced(order), id: "orders/19:1", retryMilliseconds: 1200)`,
`.heartbeat("waiting")`, or `.retry(milliseconds: 750)`. The default mode is
`typed`.

For application-owned SSE framing, select `-sse-response-mode raw` or Gradle's
`GeneratedSseServerResponseMode.RAW`. The delegate returns
`AsyncThrowingStream<Data, any Error>` for the streaming body. The route sets
`Content-Type: text/event-stream` and writes the bytes in order. The delegate
owns payload validation and supplies the UTF-8 data, field names, line endings
and blank record separators.
A chunk can contain part of a record or several records. Raw mode also uses the
disconnect-aware writer. The client continues to decode the contract's event types.

The generated client delivers the model payloads. On reconnect it sends the last
event ID in the `Last-Event-ID` header and uses the advertised delay in milliseconds.
An empty ID clears the cursor. Declare an optional `Last-Event-ID` request header
when the delegate needs to resume from that cursor. The application decides which
events to replay.

See the [SwiftPM consumer fixture](../integration-tests/swift-shared-models).

## Gradle

```kotlin
outputCategories.set(setOf(GeneratedTypeCategory.Model, GeneratedTypeCategory.Problem))
outputOwners.set(setOf("common.yaml", "https://example.org/events.yaml"))
```

Relative configuration filenames resolve against the configured source base
(default: project directory). Canonical owner identities participate in the task
cache key. Referenced dependencies remain tracked build inputs without being
added to output selection.

The former `generateModel` and `generateService` booleans have been removed.
Replace model-only configuration with `outputCategories` containing `Model`, and
include `Problem` if the old combined behavior is wanted. For service-only output,
select `Service`. Empty means all, not none.

## Generator API

Output entry points accept `GeneratedOutputSelection(categories, ownerUris)`.
`ownerUris` is a set of absolute `URI` values. The API rejects relative URIs and
never resolves them against a process working directory. Configuration adapters
can use `GeneratedDocumentUri.configuration(identifier, baseDirectory)`.

Document fragments are not part of owner identity; declaration pointers remain
separate. Queries remain part of remote document identity. Source references
resolve against their referring document and applicable dialect base rules
(including OpenAPI schema `$id`), never the CLI/Gradle configuration base.
Remote cache filenames do not replace original document identities.

IR version 3 preserves ownership and placement metadata. Re-export older serialized IR.
Flattened inputs must retain original provenance or be replaced with the original
referenced documents; the generator cannot reconstruct erased ownership.

## Shared artifacts and naming

Generated support follows its consumers. Merge-patch algorithms are emitted once
per Kotlin package, Swift module, or TypeScript module directory, and retained
when any consuming model or patch companion is selected. Python emits one set of
patch functions per selected models module. Excluding every consumer excludes
the helper too. Helpers do not reference unrelated excluded models.

The same ownership rule applies to Swift's module-shared `ModelCodingSupport`
and Kotlin/JAX-RS's package-shared `OptionalBodySupport`. Models retain thin
aliases for dynamic-property coding; body-reader providers retain their own
binding annotations and null checks. Schema-specific validators, discriminator
adapters, and decoding defaults remain attached to their declarations. Common
validation and codec implementations continue to come from the target runtimes.

TypeScript exports `MergePatchSupport` from `merge-patch-support.ts` in each
applicable directory. Its runtime configuration is shared by the model adapters
in that directory. A declared type with the same name takes precedence; the
generator allocates a distinct helper name to avoid a collision.

Generate a shared artifact using its document owner selection, then generate
consumers with their own owner selections. Compile consumers against the built
shared artifact, not copies of its generated sources. Keep package/module naming
consistent between invocations. Issue #293 separately supplies declaring-document
package/module defaults for the complete cross-language shared-artifact workflow;
output selection does not implement those naming rules.

Composition can deduplicate structurally identical models from different source
documents. Their candidate owners are preserved in IR. Selecting such a model by
owner reports an ambiguous-ownership diagnostic; reference one shared declaration
or disambiguate the declarations. Unfiltered generation retains its existing
structural deduplication behavior.
