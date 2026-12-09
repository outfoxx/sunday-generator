# Environment-aware generation

Sunday uses one model hierarchy across requests and responses. Client/server role, named deployment
profile, and payload mode are independent. A response model can be stored, edited, and submitted without
converting it to a second model type.

## Selecting an environment

All generation entry points expose `profile` and `defaultTolerance`. Tolerance defaults to `response`,
permitting declared fallbacks in responses while keeping requests strict. `all` also permits them in
requests. Explicit schema settings override this default; it does not add fallbacks to closed schemas.

```shell
sunday kotlin/jaxrs -mode client -quarkus -profile internal -default-tolerance response -out generated api.yaml
sunday swift/sunday -profile external -default-tolerance response -out generated api.yaml
```

```kotlin
sundayGenerations {
  create("client") {
    profile.set("internal")
    defaultTolerance.set(io.outfoxx.sunday.generator.Tolerance.Response)
  }
}
```

Programmatic option objects implement `EnvironmentGenerationOptions`. Use `GenerationContext` when
resolving or projecting metadata. The IR format remains version 1.

Policies and security bindings share `all`, `client`, `server`, and `profiles.<name>` scopes. Each
declaration resolves shared values, role overrides, selected-profile shared values, then selected-profile
role overrides. Local declarations override inherited declarations. Missing members inherit.
Operation tags continue to control service grouping and exclusion independently of environment scopes.

## Directional model validation

| Payload mode | Boundary |
| --- | --- |
| Request | A client sends or a server receives |
| Response | A server sends or a client receives |

Both modes check schema constraints. A declared enum fallback or tolerant union is permitted in
responses. Requests reject fallback instances by default, including manually constructed fallbacks
whose raw value looks recognized. `x-sunday-tolerance: response` explicitly retains strict requests;
`x-sunday-tolerance: all` allows fallback values in requests. RAML uses `(sunday.tolerance)` with the same
values. A schema setting overrides the build default. Neither setting adds a fallback to a closed enum
or an ordinary union. Enum fallbacks still require `x-unknown-value`.

Constructors and standalone codecs use response semantics. Request boundaries validate the current
model on every execution, including deferred requests, so an earlier successful application check does
not authorize later mutations. Omitted PATCH properties remain omitted; an explicit null is checked
separately. Validation does not change application-owned model values.

Use the target's native validation API where available:

- **Kotlin:** Hibernate Validator / Bean Validation groups `ModelMode.Request` and
  `ModelMode.Response`, from `io.outfoxx.sunday.validation.javax` or `.jakarta`. For example,
  `validator.validate(item, ModelMode.Request::class.java)` returns native violations. Constructors and
  Sunday boundaries use the same constraints. Named scalar, collection, and constrained union schemas
  expose native validation views, for example `validator.validate(CodesValidation(codes), ModelMode.Request::class.java)`.
  The view retains the original value and checks current collection contents on each call.
  Select a payload mode explicitly; dynamically typed extension containers cascade that mode through
  nested lists and maps using the application's registered native validator. The `Default` group alone
  does not select directional extension validation.
  Named model values in extension storage retain their generated model type; replacing them with a raw
  map or Jackson tree is rejected at a model boundary. Overlapping object patterns preserve the decoded
  model's identity and use native property constraints to validate the other participating schemas,
  without constructing or serializing replacement models. Inherited additional-property constraints
  remain effective after decoding and later mutation.
  Generated model support requires the matching
  `sunday-validation-javax` or `sunday-validation-jakarta` artifact. Quarkus integration uses
  `sunday-jaxrs-quarkus` and the application's managed validator. Kotlin consumers must compile with
  `-Xemit-jvm-type-annotations` so native validation sees collection-element constraints. The Gradle
  generator plugin enables this for Kotlin/JVM projects; CLI consumers configure their Kotlin compiler.
  JAX-RS clients register `ClientModelValidation`; plain JAX-RS servers register
  `ServerModelValidation` alongside their native Bean Validation integration. Quarkus discovers the
  server adapter from the runtime artifact. Invalid request entities produce HTTP 400 before application
  invocation; invalid application responses produce HTTP 500 before encoding. Client request and response
  codecs select their respective schema metadata independently, including root collections.
- **TypeScript:** resolve the existing Zod schema with `runtime.forMode('request')` or
  `runtime.forMode('response')`. For example,
  `runtime.forMode('request').resolveSchema(ItemSchema).safeEncode(item)` checks a model in its encoding
  direction. Native `parse` / `safeParse` check wire input. The same schema definition owns predicates
  in both directions.
- **Python:** use Pydantic's context, for example
  `Item.model_validate(item, strict=True, context={'mode': ModelMode.REQUEST})`, or the equivalent
  `TypeAdapter` call. `SundayModel` revalidates current instance fields rather than accepting an existing
  instance unchecked. The Litestar `SundayPlugin` validates request entities before application code and
  reports invalid input as HTTP 400.
  Instance revalidation reports `model_key_conflict` when an extra property collides with a field's
  wire alias, or when changing alias/name lookup would overwrite a distinct value. The diagnostic
  retains the original property path. Ordinary input alias selection remains native Pydantic behavior;
  existing instances, extras, and presence sets are never modified by validation.
- **Swift:** objects and enums implement `isValid(_:)` and `validate(_:)` with an explicit `.request` or
  `.response` argument. Named schemas also have a type-associated validator, such as
  `ItemValidation.isValid(item, .request)`. `validate` collects diagnostics while calling the canonical
  `isValid` implementation once. `ModelValidationError` exposes reason codes and wire paths. Initializers,
  codecs, and transport hooks delegate to the generated validator. Lazy field views retain the schema
  identities covered by a stored subtype. Independent overlapping schemas therefore check their own
  restrictions, while already validated decoded children avoid redundant subtype checks.

Constraints declared alongside union alternatives belong to the union use site. A reusable payload may
therefore be valid independently but invalid under a union with tighter common constraints. Native
validation metadata and Swift's canonical validators preserve that distinction without replacing the
payload model. Checks apply during decoding and again at the payload boundary, including after mutation.
Common discriminator constraints inspect the wire tag without converting a reusable payload's enum to
another enum class. Absent optional fallback fields remain absent in validation views, matching encoding.
Kotlin decoding views use the codec's converted temporal values while retaining exact numeric tokens,
wire presence, and unknown keys for common constraints. Existing timestamp serialization stays unchanged.
Swift also validates event envelopes, external discriminators, and unions stored as `AnyValue` through
normalized field views; these checks do not construct or reparse application models.

Typed path, query, header, and cookie parameters participate in request validation wherever the target
supports that parameter location. Conversion can retain an unknown value; request-mode validation then
rejects it before transmission or server delegate invocation unless the schema permits request tolerance.
Collection elements follow the same rule. Sunday transports invoke the generated `parameterValidation`
(`parameter_validation` in Python) callback on every request build, including bodyless and deferred
requests, so mutating a captured collection cannot bypass a previous check. The callback delegates to
the same native model validators (or Swift canonical validators) as body validation. Optional parameters
remain omitted when absent. Invalid event requests close without reconnecting; event APIs preserve
native validation failures within their transport error contract. Raw binary streams retain their
transport-specific contracts.

## Client parameter defaults

Client arguments preserve schema nullability and also allow absence when a parameter is optional or
has a declared default. This applies to path, query, header, and cookie parameters where the target
supports them, and to generated base-URI helpers. Required parameters without nullability or a default
remain required. Body payloads keep their existing presence contract.

Client methods use language-level defaults when arguments are omitted (`undefined` in TypeScript).
Explicit `null`, `nil`, or `None` remains absent, including for path parameters and base-URI variables.
Sunday omits absent parameter values and expands undefined URI-template variables according to RFC 6570:
`/items{/id}` becomes `/items` when `id` is absent, while an empty string produces `/items/`.
Native frameworks retain their own parameter-conversion behavior. The generator does not classify path
templates or replace explicit nulls with defaults. Enum and URI defaults retain their declared types,
and zero and false values are preserved.

JAX-RS client methods also declare Kotlin default arguments, including aggregate subresource locators;
explicit nulls reach the native proxy unchanged. Server defaults remain framework-owned: JAX-RS uses
`@DefaultValue`, and Litestar supplies defaults even for parameters marked required in the contract.
Runtime validation checks supplied values without substituting defaults for absent values.

## Scoped policies

```yaml
x-sunday-policy:
  all:
    timeout: PT5S
  client:
    rateLimit: {value: 3, window: PT1S}
  server:
    rateLimit: {value: 7, window: PT1S}
    circuitBreaker: {failureRatio: 0.5}
  profiles:
    internal:
      client:
        retry:
          maxRetries: 1
          retryOn: [{problem: unauthorized}]
          abortOn: [{problem: forbidden}]
```

Tags, paths, and operations contribute policy declarations in that order. Conflicting peer tags are
errors. `false` disables an inherited policy; exception lists replace inherited lists, and `[]` clears a
list. Exception references may be class names or `{problem: name}` references to generated exceptions.
Flat policies and `clientRateLimit` / `serverRateLimit` are rejected; update specifications directly.

Quarkus emits native SmallRye annotations on concrete resource boundaries and selected client methods.
Delegates do not repeat server enforcement. `skipOn` uses SmallRye's native behavior: matching outcomes
count as successes in the circuit breaker's rolling window.

### Swift Hummingbird server timeout

A server timeout applies to one delegate invocation after authorization, parameter
binding and body validation. For example, `x-sunday-policy: {server: {timeout: PT0.25S}}`
gives the delegate 250 milliseconds. The generator honors the selected profile,
retains nanosecond precision and omits the deadline when the resolved timeout is
`false`. A zero duration expires before delegation.

On expiry, Sunday cancels the delegate and waits for its child task to finish
before returning HTTP 504 with an `application/problem+json` body. A delegate
that ignores cancellation can delay the response. Caller cancellation propagates
separately. For SSE, the deadline covers obtaining the stream from the delegate.
An established stream continues under its own cancellation lifecycle.

### Swift Hummingbird server retries

`server.retry` repeats a delegate that throws a matching error. For example:

```yaml
x-sunday-policy:
  server:
    timeout: PT1S
    retry:
      maxRetries: 2
      delay: PT0.05S
      jitter: PT0.01S
      maxDuration: PT5S
      retryOn: [{problem: order-busy}]
      abortOn: [{problem: MissingOrderProblem}]
```

Two retries allow three sequential delegate calls. Each gets a fresh timeout.
Authorization, binding and body validation run once. SSE retries cover acquiring
the stream. An error after streaming starts ends that stream. Apply retries to
mutating operations only when the delegate can safely repeat their side effects.

Defaults are three retries, zero base delay, 200 ms jitter and a three-minute
retry budget. Jitter adds a uniformly sampled offset within ±`jitter` to the
delay, with a floor of zero. A `maxRetries` of -1 removes the count limit.
A `maxDuration` of zero removes the time limit. The elapsed budget controls
admission to subsequent attempts. An attempt already running keeps its own
timeout. On exhaustion the route handles the last delegate error normally.

`abortOn` takes precedence over `retryOn`. An omitted `retryOn` matches all
delegate errors except cancellation. An explicitly empty list matches none.
Problem selectors accept generated Sunday Problem names and concrete Problem
schemas declared on the operation. The MicroProfile `org.eclipse.microprofile.faulttolerance.exceptions.TimeoutException`
selector maps to `SundayTimeout.Expired`. The SmallRye rate-limit exception maps to `SundayRateLimit.Rejected`, and the MicroProfile
open-circuit exception maps to `SundayCircuitBreaker.Open`. Other JVM exception names and HTTP
status selectors produce a generation error. Returned responses, including
typed error responses, complete the delegate call successfully.

### Swift Hummingbird server rate limits

A server rate limit shares capacity across requests to the same operation. For example,
this policy allows up to 20 attempts in a rolling second and requires 10 ms between
attempts. Authorization and input binding run before admission. Each retry needs a new
admission, and the per-attempt timeout starts once admitted.

```yaml
x-sunday-policy:
  server:
    rateLimit: {value: 20, window: PT1S, minSpacing: PT0.01S, type: ROLLING}
```

The resolved policy requires a positive integer `value`. The defaults are a one-second
window, zero minimum spacing, and `FIXED`. Fixed windows reset on boundaries measured
from store initialization. Rolling windows account for the most recent attempts. Both
count rejected attempts. A `SMOOTH` bucket starts with one permit and refills up to
`value` at a uniform rate. It consumes a permit only on admission. Every attempt updates
minimum spacing. A denial returns HTTP 429 Problem Details and a `Retry-After` delay
rounded up to whole seconds. Concurrent arrivals may change the next admission time.

Generated service and aggregate registration accept `rateLimitStore:`. The default
`SundayMemoryRateLimitStore` owns process-local state. To share a quota across replicas,
inject a `SundayRateLimitStore` backed by a shared service. Its async `acquire(for:policy:)`
receives the API identity, HTTP method, route template, and resolved settings. Use a
deployment-specific namespace and one atomic backend operation to check and update
capacity and spacing with the backend's clock. Return `.allowed` or
`.denied(retryAfter:)`, or throw on backend failure. A store failure surfaces as HTTP
503 and prevents that attempt from reaching the delegate. The retry selector
`io.smallrye.faulttolerance.api.RateLimitException` matches an admission denial.

### Swift Hummingbird server circuit breakers

```yaml
x-sunday-policy:
  server:
    circuitBreaker:
      requestVolumeThreshold: 4
      failureRatio: 0.75
      delay: PT5S
      successThreshold: 2
      failOn: [{problem: order-busy}]
      skipOn: [{problem: MissingOrderProblem}]
```

With these settings, three failed completions in the most recent four open
the circuit. The triggering call keeps its original result. Subsequent calls
receive HTTP 503 with an `application/problem+json` body. After five seconds
the breaker admits up to two probes. Two successes close it and clear its
history. A failed probe restarts the open delay. Defaults are a 20-call
window, a 0.5 failure ratio, a five-second delay, and one successful probe.

Normal returns count as successes. Thrown errors count as failures by default.
`skipOn` takes precedence over `failOn`; a skipped or unmatched error still
propagates and occupies a successful slot. Swift caller cancellation releases
an outstanding probe and contributes no failure. Breaker selectors use the
same generated Problem types and mapped exceptions as retry. An open circuit
is selectable as `org.eclipse.microprofile.faulttolerance.exceptions.CircuitBreakerOpenException`.

The generated route applies retry, breaker, rate limit, timeout, then delegate.
Each retry gets its own breaker admission. Open calls consume no rate-limit
capacity. A streaming operation records the result of acquiring its stream.
The 503 reports the result of this server attempt. A caller with a client-side
breaker classifies the response under its own policy and uses its own open delay.
The server does not instruct clients to open their breakers.

Registration accepts `circuitBreakerStore:` and defaults to
`SundayMemoryCircuitBreakerStore`. Replicas can share state through an
application-supplied `SundayCircuitBreakerStore`. Its admission and completion
operations use the API identity, HTTP method and path template as their key.
The store owns the open deadline and probe reservations. Late completions
from an earlier state generation cannot change the current state.

### HTTP status selectors for Quarkus clients

`retryOn`, `abortOn`, `failOn`, and `skipOn` accept mixed lists:

```yaml
x-sunday-policy:
  client:
    timeout: PT5S
    retry:
      maxRetries: 2
      delay: PT1.25S
      jitter: PT0.25S
      maxDuration: PT30S
      retryOn: [{problem: rebuilding}, jakarta.ws.rs.ProcessingException, 5XX]
      abortOn: [401, 403, 404]
    circuitBreaker:
      requestVolumeThreshold: 10
      failureRatio: 0.5
      delay: PT30S
      skipOn: [401, 403, 404]
```

An integer selects an exact HTTP status in `100..599`. Strings such as `5XX` select a family;
`"500-599"` selects an inclusive ascending range. Numeric strings are also accepted. Other strings
must be qualified exception class names. `{problem: name}` continues to select a generated exception.
Each selector list replaces its inherited list as a whole; `[]` clears it. Profiles and `false` retain
their normal behavior. Within a list, selectors are ORed. Abort/skip matches win over retry/fail matches,
including when a registered Problem subtype matches both a class and a status selector. A supplied
positive list replaces the implicit `Exception` default: `retryOn: [503]` does not retry other exceptions.
Omitting a positive list retains the runtime's `Exception` default.

Status selectors match both the configured Problem library's exception status and
`jakarta.ws.rs.WebApplicationException.response.status`, including wrapped causes.
The latter preserves status-based policies when the REST client's default mapper handles
an empty or non-Problem error response; no additional status-classification provider is needed.
This classification does not decode, consume, or replace the response body.

A selected status selector explicitly opts that operation into generated SmallRye `Guard` enforcement.
Use CLI `kotlin/jaxrs -mode client -quarkus` or Gradle `framework = JAXRS`, `mode = Client`,
`quarkus = true`; both use the same contract syntax and `profile` selection. No additional switch is
required. Selecting Quarkus alone leaves class-only policies unchanged. Other targets and server-mode
status policies fail generation. Scoped client authentication with its generated authentication retry
boundary is currently rejected for status policies; select a profile without status selectors for that
combination. Streaming (`Multi`, `Flow`, SSE) and `Future` return modes are also rejected. Native REST client providers and native OIDC interception remain in place.

Each generated client contains a nested `object Guards` with CDI-qualified producer fields. Only
`@ApplyGuard` is applied to the operation, replacing its timeout, retry, breaker, and rate-limit
annotations together. Identical policies share a factory with a stable generated name, while each
operation receives a distinct guard and identifier. Breaker and rate-limit state therefore remain
independent. A generated `META-INF/beans.xml` enables CDI discovery when the client is packaged in a
JAR; include generated resources alongside the compiled sources. The Gradle plugin packages it
automatically and preserves an application-owned bean descriptor. No application-written guard
registration or wrapper is needed. The feature requires Jakarta CDI and SmallRye Fault Tolerance's `Guard`
and `ApplyGuard` API. The supported runtime baseline for this feature is Quarkus 3.39.4
(SmallRye Fault Tolerance 6.11.2), exercised by the HTTP integration suite. Include
`io.quarkus:quarkus-smallrye-fault-tolerance`, which supplies the API and CDI implementation, plus
the configured Problem library (for example, `io.quarkiverse.resteasy-problem:quarkus-resteasy-problem`).

Classification reads the configured Problem library's effective status accessor, including registered
subclasses; it does not parse response bodies or change exceptions. Continue configuring JSON/CBOR
Problem decoding and generated subtype registration as usual. A non-Problem exception is matched only
by its class selectors. A malformed successful response is not assigned an HTTP failure status.
Predicates inspect the cause chain without looping on cycles; exclusions anywhere in that chain win.
This follows SmallRye's non-compatible cause-inspection model, while making exclusion precedence
explicit. Cancellation is always excluded from retry. Suspend methods use `@ApplyGuard` interception,
not direct programmatic guard calls.

The guard identifier is the fully qualified producer field name in `<Service>.Guards`. Use that identifier for
runtime overrides, for example:

```properties
smallrye.faulttolerance."example.api.AccountsAPI.Guards.fetch".retry.max-retries=4
```

Native global overrides, enabled-strategy switches, timing, and thresholds remain supported. Existing
class/method-specific override keys must migrate to the guard identifier for opted-in operations.
Predicate selectors remain contract-owned and cannot be replaced through `retryOn`/`abortOn` or
`failOn`/`skipOn` runtime configuration. Metrics use the intercepted method; the circuit-breaker
maintenance name is the guard identifier. Unsupported strategies are rejected by the contract reader.
See [SmallRye reusable guards](https://smallrye.io/docs/smallrye-fault-tolerance/6.11.1/reference/reusable.html)
for configuration and asynchronous behavior.

## Client acquisition and server providers

Security schemes describe wire requirements. Scoped `x-sunday-security` bindings select application
providers. They do not replace logical schemes, OAuth scopes, server issuer/audience trust, or complete
AND/OR alternatives. Public `security: []` operations remain public. If multiple configured alternatives
are usable, select a complete alternative explicitly. See [the IR security contract](sunday-ir-format.md#scoped-security-bindings).

Profiles containing bindings must be selected explicitly. Plain HTTP bearer schemes never imply token
acquisition. Client credentials, authorization codes, token stores, and secrets remain runtime inputs.
Acquisition URLs may be supplied by the selected application's provider when deployment configuration
owns them. A provider must resolve missing endpoints before attempting an OAuth exchange.

API, path, and operation declarations can override a scheme's acquisition binding by logical name:

```yaml
x-sunday-security:
  profiles:
    internal:
      client:
        bindings:
          bearerAuth: {provider: graphs, flow: clientCredentials}
    external:
      client:
        bindings:
          bearerAuth: {provider: application, flow: external}
```

These overrides follow declaration precedence and survive composition. Separate services can share
one wire scheme while selecting different application providers. They never alter `security` requirements.

Server bindings remap each logical scheme to the selected validation provider; applications register
that provider using the generated security setup API.

Sunday's Kotlin, Swift, TypeScript, and Python runtimes expose a `TokenManager` and application token
providers. Their transports use generated bindings to acquire credentials. OAuth providers support
client credentials, application-managed authorization-code/PKCE, and refresh-token rotation. External
and static providers supply credentials through the same contract. An authorization-code session that
cannot refresh requires fresh application authorization; it never reuses a consumed code.

Token identity includes provider/client identity, profile, endpoints, scopes, audience/resource, and
relevant grant inputs. Shared managers coalesce concurrent renewal, apply expiry skew, and honor
cancellation. Applications must change client/grant identity when those inputs change. Sunday transports
allow at most one authentication recovery per invocation and only for a safe, bodyless request with an
invalid-token bearer challenge. Quarkus associates each native transport attempt with its own identity;
late responses and credential callbacks cannot change a later attempt's recovery classification. They do
not automatically replay 403 responses or unsafe requests.

### Supported client flows

| Target | Client credentials | Application-managed authorization code / PKCE | External / static provider | Refresh-token rotation |
| --- | --- | --- | --- | --- |
| Kotlin / Sunday | Supported | Supported | Supported | Supported |
| Swift / Sunday | Supported | Supported | Supported | Supported |
| TypeScript / Sunday | Supported | Supported | Supported | Supported |
| Python / Sunday | Supported | Supported | Supported | Supported |
| Kotlin / Quarkus REST client | Native named OIDC client | Diagnosed as unsupported | Use an application REST provider without acquisition bindings | Native OIDC lifecycle |

Applications own interactive authorization and token storage. The four Sunday clients use the same
bounded recovery contract; the Quarkus integration shares its invocation budget with native fault-tolerance
policies. Plain JAX-RS transports retain explicit application providers and diagnose acquisition bindings
that require the Quarkus integration.

### Quarkus named OIDC clients

Quarkus client generation supports bearer `clientCredentials` bindings through native named OIDC
clients. Method-level `@ClientAuthentication` bindings select isolated clients by profile, acquisition
endpoints, and scopes. A binding's `provider` names application configuration:

```properties
quarkus.oidc-client.service-identity.client-id=my-client
quarkus.oidc-client.service-identity.credentials.secret=${CLIENT_SECRET}
# Optional deployment override of the selected binding's acquisition endpoint:
quarkus.oidc-client.service-identity.token-path=https://deployment.example/token
```

Generated defaults supply the grant, declared scopes, and selected endpoints. They defer token
acquisition until an authenticated method executes. Native OIDC handles caching and refresh rotation.
The application can override acquisition configuration without changing server trust settings.

Include generated `META-INF/services` resources when packaging. The Gradle plugin merges registrations
from all generations in each source set. Other build systems must retain and merge those descriptors.
The application needs `sunday-client-quarkus`, which includes the reactive REST client, native OIDC
client, and SmallRye Fault Tolerance extensions. The credential filter delegates acquisition, expiry,
and rotation to Quarkus's `TokensHelper`; concurrent recovery of a rejected lease is coalesced.

Generated public methods allocate one invocation context. Their `WithRetry` helpers own the native
`@Retry` policy, and their `Transport` helpers retain timeout, rate-limit, and circuit-breaker policies.
Applications call the public methods; native method-specific configuration addresses the corresponding
helper. Typed retry and breaker exception lists retain their declared meaning. Authentication recovery
uses the declared retry budget, or one authentication-only retry when no retry policy is declared.
Repeated 401 responses, missing invalid-token challenges, 403 responses, and unsafe requests stop
authentication replay. The original native exception reaches the application. Streamed subscriptions
are never automatically replayed; an explicit retry policy on an acquired streaming client is diagnosed.

Do not combine a legacy class-level `rest-client.oidc-client` setting with scoped bindings on the same
client; generation diagnoses that conflict. Unsupported native acquisition flows or transports produce
an actionable diagnostic. Use a Sunday client or an explicit application JAX-RS provider for those flows.

## Public metadata and rollout

Project source or IR metadata to the external client profile before distributing SDK contracts.
`GeneratedSourceEnvironmentProjection` and `GeneratedApi.projectEnvironment` share this behavior:
internal bindings and policies are removed while wire security and applicable external metadata remain.
Standard OAuth/OIDC endpoints must already be public; projection does not rewrite them.

The compiler-backed environment-aware tests use these companion runtimes:

| Target | Runtime version | Distribution |
| --- | --- | --- |
| Kotlin | `2.0.0-beta.16` | Maven Central, including validation and Quarkus client artifacts |
| Swift | `2.0.0-beta.17` | Swift Package Manager Git tag |
| TypeScript | `2.0.0-beta.11` | npm; Node.js 22 or later |
| Python | `2.0.0-beta.10` | Released Git tag until PyPI publication |

Compiler-backed tests use these released dependencies by default. Set `SUNDAY_KOTLIN_PATH`,
`SUNDAY_SWIFT_PATH`, `SUNDAY_TYPESCRIPT_PATH`, or `SUNDAY_PYTHON_PATH` explicitly to verify a runtime
checkout. The TypeScript checkout must already be built. `-PuseLocalSundayKt=false` disables Kotlin
composite substitution even when its path is set.

Release and verify companion runtime artifacts before distributing generator output that references
new APIs. Then generate and compile server stubs, internal clients, and external SDKs before promoting a
consumer's shared generator version.


## Configuration-based client construction

Sunday HTTP clients generate server configuration types and require an application-supplied transport
factory. Server security profiles can be selected independently of the generation profile used for
policies. Client projection preserves all applicable client security profiles for these factories.
See [client configurations](client-configurations.md) for credentials, transport adapters, profile
precedence, and the `generateClientConfig` opt-out.
