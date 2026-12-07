# Implementing the Swift Hummingbird server

## 1. Share one model module on Linux and macOS

Generate the contract's models **once** into a Swift module such as `OrdersModels`. Both the generated client and the generated server depend on that target. An `OrdersModels.Order` returned by the client must be directly acceptable wherever the server delegate expects that type. The same rule applies to PATCH companions, event payloads and typed Problems.

Use a second, lower-level module, proposed name **`SundayCore`**, for Sunday's reusable model primitives. Add it as a library product of the existing `sunday-swift` package. This allows one SwiftPM resolution and version of those primitives across a client and a server. The proposed dependency graph is:

| Swift target | Direct dependencies relevant to sharing |
| --- | --- |
| `SundayCore` in `sunday-swift` | Foundation and the portable dependencies actually used by its model primitives |
| `OrdersModels` in the contract package | `SundayCore`, plus products imported directly by generated models or custom type mappings |
| `Sunday` in `sunday-swift` | `SundayCore` and the client transport/authentication dependencies for the platform |
| `SundayHummingbird` in `sunday-swift` with the `HummingbirdServer` trait | `SundayCore`, Hummingbird and the maintained server libraries used by the adapter |
| Generated `OrdersClient` / `OrdersServer` | Both import `OrdersModels`. The client uses `Sunday` for transport. The server uses `SundayHummingbird` and Hummingbird where its public route API requires it. |

**Runtime extraction in `sunday-swift`.** Start from symbols referenced by real generated models. Move the validation modes, protocols, context, diagnostics and numeric validation, PATCH operations, `Problem` and `GenericProblem`, and the value types and helpers those definitions actually use. Trace the dependencies of each public signature. For example, the numeric validator directly imports PotentJSON and PotentCodables, and `Problem.statusCode` exposes `HTTP.StatusCode`. Keep transport-specific behavior on the client side: today's `ProblemRegistration` captures a closure over `Transport`; the server only needs the typed Problem and its wire identity to encode a thrown value. Preserve the existing `import Sunday` API through public aliases and forwarding where required. Compile an **old, unregenerated** client fixture that uses qualified and unqualified Sunday names against the new package. [Runtime manifest](https://github.com/outfoxx/sunday-swift/blob/2.0.0-beta.22/Package.swift), [validation implementation](https://github.com/outfoxx/sunday-swift/blob/2.0.0-beta.22/Sources/Sunday/ModelValidationNumber.swift), [client Problem registration](https://github.com/outfoxx/sunday-swift/blob/2.0.0-beta.22/Sources/Sunday/ProblemRegistration.swift).

**Linux client and build graph.** First compile a standalone SwiftPM consumer that depends only on `SundayCore` and `OrdersModels` on a native Linux runner and on macOS. Then compile a consumer that includes `OrdersClient` and runs a request on each platform. The current generator fixture pins beta.20, and even beta.22 gives `Sunday` an unconditional AppAuthCore dependency and imports Apple Security and OSLog in client sources. Scope those dependencies and platform-specific implementations to their supported targets, use FoundationNetworking where needed, and exercise an actual Linux HTTP transport. For streamed responses use incremental delivery and cancellation; a buffered download cannot pass the live SSE test. Keep Apple credential/trust integrations and the Network-based mock listener in their respective targets. Re-run existing Apple client suites to catch compatibility regressions. [Generator fixture](../generator/src/test/resources/swift/compile/local/Package.swift), [runtime trust implementation](https://github.com/outfoxx/sunday-swift/blob/2.0.0-beta.22/Sources/Sunday/ServerTrustPolicyManager.swift).

**Generator extraction in `sunday-generator`.** Factor the model/Problem naming, placement, rendering and shared helper emission out of `SwiftSundayIrGenerator` for both Swift backends. Update the Swift symbol mappings and hard-coded validation module references. Keep client operation types, credential handling and transport-specific registrations in the client renderer. Drive declaration identities, generated code and manifests from the same resolved placement. The existing client can nest operation-local types under its generic service; place a type referenced by both roles in the shared module, including synthetic response unions, discriminator companions and externally mapped types. Preserve default nesting for existing single-target generation. Exercise visibility across module boundaries without exposing internal coding helpers unnecessarily. [Swift emitter](../generator/src/main/kotlin/io/outfoxx/sunday/generator/swift/SwiftSundayIrGenerator.kt), [runtime symbol mappings](../generator/src/main/kotlin/io/outfoxx/sunday/generator/swift/utils/SundaySwiftTypes.kt), [validation symbol mappings](../generator/src/main/kotlin/io/outfoxx/sunday/generator/swift/utils/SwiftModelValidation.kt).

For an OpenAPI fixture, use the existing placement vocabulary:

```yaml
x-sunday-placement:
  swift:
    models: {module: OrdersModels}
    client:
      services: {module: OrdersClient}
    server:
      services: {module: OrdersServer}
```

Write three artifacts into separate output roots. Use `-category models -category problems` once for the shared artifact and `-category services` independently for the client and server. Keep contract revision, referenced documents, custom mappings and model-shaping options aligned across invocations. Role-specific service settings may differ. Use the same generated model sources on both operating systems. [Placement](declaration-placement.md), [output ownership and selection](output-selection.md).

**Acceptance.** Start with the existing client and a hand-written Swift function consuming the shared model, then replace the function with the generated server delegate in step 2. A consumer importing all three contract modules must pass a returned value directly to the delegate. Exercise a constrained value, a discriminator, omitted/null/set PATCH fields and a typed Problem across module boundaries. Check both request and response validation on the same model. Make the Swift compiler harness select an installed supported toolchain on Linux: it currently sends every non-macOS host to Docker and pins that fallback to Swift 5.3. Update the fallback and fixture locks for the Swift 6.2 baseline, and include OS, architecture, compiler, manifests and dependency pins in cache keys. [Cross-module tests](../generator/src/test/kotlin/io/outfoxx/sunday/generator/swift/SwiftPlacementTest.kt), [compiler selection](../generator/src/test/kotlin/io/outfoxx/sunday/generator/swift/tools/SwiftCompiler.kt), [Docker compiler](../generator/src/test/kotlin/io/outfoxx/sunday/generator/swift/tools/DockerSwiftCompiler.kt).

## 2. Ship one generated client-to-server operation

Expose `SundayHummingbird` as a library in `sunday-swift` behind the `HummingbirdServer` trait. Put reusable request binding, response writing, Problem handling and Hummingbird extensions here. Start with one typed path parameter, one JSON request, one success response and one declared Problem. Use async throwing delegates, Sendable values where they cross isolation boundaries, and request-local context. Let the application own its router, listener and delegate lifetime.

Add `SwiftHummingbirdIrGenerator` and register `swift/hummingbird` beside `swift/sunday`. Export IR with `GenerationMode.Server`; reuse the Swift registry, shared emitter, output selection and reference resolution. Generate a delegate protocol and route registration function per service; add aggregate registration when selected. Preserve public single-target CLI behavior. The current Gradle task constructs a Kotlin registry before dispatching to JAX-RS or Sunday. Give Swift generation a Swift-specific task path sharing document capture, placement and cache inputs; test that the Gradle and CLI entry points generate equivalent compiled modules. [Swift CLI](../cli/src/main/kotlin/io/outfoxx/sunday/generator/swift/SwiftSundayGenerateCommand.kt), [command registration](../cli/src/main/kotlin/io/outfoxx/sunday/generator/Main.kt), [Gradle task](../gradle-plugin/src/main/kotlin/io/outfoxx/sunday/generator/gradle/SundayGenerate.kt).

**Acceptance.** Generate the three Orders targets from a contract, compile them together, mount the generated routes on a loopback listener, and use the generated client to call them. Cover success, a typed error decoded by the client, and invalid input rejected before the delegate runs. Run on Linux and macOS. This first end-to-end fixture becomes the consumer for subsequent increments.

## 3. Complete HTTP bindings and validation

Extend the runtime and emitter together, one wire behavior at a time. Cover path/query/header/cookie parameters, collection serialization and defaults, absent versus empty bodies, JSON, CBOR where declared, form and binary bodies, media wildcards and explicit Content-Type parameters. Add typed response variants, headers, no-content responses and `201 Location`. Preserve Problem status, type URI, extensions and negotiated encoding. Apply request validation before delegation and response validation before committing headers. Use real media round trips for supported features and source-located errors for unsupported bindings. [Server adapter contract](server-resource-adapters.md), [directional validation](environment-aware-generation.md#directional-model-validation), [Problem fields](problem-standard-members.md).

**Acceptance.** Port representative existing server fixtures and assert captured delegate arguments, validation paths, exact binary bytes, HTTP status/headers and typed client results. Cover each input kind through the compile-first checks in step 7.

## 4. Enforce authentication and authorization

Generate each route's effective policy from the shared endpoint IR, including inheritance, public overrides and profile-selected providers. Implement the evaluator in `SundayHummingbird`. Use HummingbirdAuth for its supported identity/middleware primitives and JWTKit for signature verification when configured. Provide async named validators and scheme-specific extraction for Basic, bearer, other HTTP schemes, header/query/cookie API keys, OAuth/OIDC and mTLS. For OIDC, separate issuer/audience configuration from discovery, JWKS refresh and optional introspection. Validate required bindings when mounting the service.

Keep evidence per scheme, reuse each validation result per request, and explicitly select the subject for multi-scheme requirements. Run Zanzibar checks with that subject and the generated relation/object extraction. Keep the relationship checker injectable; an OpenFGA HTTP adapter supplies the optional backend integration. Preserve generic authenticated-user mode and opt-in scheme enforcement. [Security contract](openapi-security-enforcement.md).

**Acceptance.** Exercise 401 challenges, 403 for insufficient permissions, AND/OR alternatives, duplicate credentials, missing providers, signed JWT key rotation, real mTLS, independent Zanzibar denial and backend errors. Assert zero delegate invocations on rejection and isolation between concurrent requests.

## 5. Implement SSE in the Sunday server runtime

Own the event envelope, encoder and Hummingbird streaming-body adapter in `SundayHummingbird`. Generate typed and discriminated payload streams, outbound envelopes and raw frame responses. Encode multiline data, comment-only heartbeats, IDs and reconnect delays. Make status and headers available before the first write and propagate disconnect cancellation to the producer. Document the boundary after response commitment, when a failure can only terminate the stream. [SSE modes and wire behavior](server-sse.md).

**Acceptance.** The generated client receives the first event while the producer is still running. Verify envelope bytes and raw extension fields separately, then disconnect a slow consumer and observe producer termination. Cover HTTP-bound AsyncAPI 2/3 and composed OpenAPI framing. Diagnose unsupported broker operations in the Hummingbird output.

## 6. Implement the four Sunday-owned fault-tolerance policies

The generator emits resolved settings for the server role and selected profile. The runtime composes them around an authorized, validated delegate invocation. Use an injectable monotonic clock, controllable jitter and independent per-operation breaker/limiter state. Keep security checks outside retries. [Policy model](../generator/src/main/kotlin/io/outfoxx/sunday/generator/ir/GeneratedPolicyValues.kt), [behavior and package review](swift-hummingbird-assessment.md#fault-tolerance-package-decisions).

| Runtime increment | Acceptance case |
| --- | --- |
| Timeout | Cancel the attempt on expiry, distinguish timeout from caller cancellation, and await termination before starting another attempt. Exercise a delegate that delays cancellation. |
| Retry | Cover finite and unlimited counts, total retry duration, additive jitter, abort-before-retry precedence and matching declared Problems. Preserve the last error. Prevent replay of a consumed stream or committed response. |
| Circuit breaker | Test rolling request count and failure ratio, skip-as-success accounting, open delay and half-open success threshold. Admit concurrent probes according to the reference behavior. |
| Rate limit | Test fixed, rolling and smooth windows, minimum spacing, initial permits, whether rejections consume budget and time until retry. Assert atomic decisions under concurrent calls. |

**Acceptance.** Run a combined policy fixture in the order retry → breaker → rate limit → timeout → delegate. Verify attempt and delegate counts, per-operation isolation, and the outcomes observed by the client. Flag JVM-only exception selectors and server-unsupported status selectors during generation.

## 7. Verification and release sequence

1. For each change, run formatting/lint and focused unit tests first. Use `./gradlew ktlintCheck` for the generator, Swift runtime unit tests for codecs/policies, and a deterministic clock for timing-sensitive cases.
2. Compile generated Swift through `CompiledGeneratedSources` before inspecting or snapshotting it. Cover RAML, OpenAPI, HTTP-bound AsyncAPI and composed inputs, including services-only output linked against separately generated models/Problems. Run the existing client regression tests, the Gradle task tests and `./gradlew check`. [Test invariant](../AGENTS.md), [Swift compile harness](../generator/src/test/kotlin/io/outfoxx/sunday/generator/swift/tools/TypeCompiler.kt).
3. Run Hummingbird router tests, then live HTTP/TLS, streaming and generated-client interoperability on native Linux and macOS. Keep the platform test results distinct. Run existing Apple client platform tests for the runtime extraction. These changes have no UI surface.
4. Publish a `sunday-swift` tag containing `SundayCore`, the compatible client, and `SundayHummingbird`. Pin that release in the generator fixtures and release the generator/CLI/Gradle artifacts after hosted checks pass. From a clean consumer, resolve published artifacts, generate all three targets and repeat the round trip on both platforms with local overrides disabled. Verify both dependency resolution and execution.

The existing `SundayServer` in-process mock can be renamed to `SundayHTTPTestServer` on its own compatibility schedule. Its loopback client tests remain valuable throughout the rollout. The production runtime uses its own library product and import from the first increment.
