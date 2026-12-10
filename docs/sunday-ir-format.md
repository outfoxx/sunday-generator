# Sunday IR Format

Sunday IR is the durable YAML contract between source specifications and generated code.

The first phase writes source specs into IR. RAML, OpenAPI 3.1, and AsyncAPI readers produce the same contract while Kotlin, Swift, and TypeScript generators consume IR instead of source-specific parser objects. AMF remains scoped to RAML parsing; OpenAPI and AsyncAPI use native YAML readers.

The native OpenAPI reader resolves local, external file, and public HTTP(S) `$ref` targets before conversion. Shared documents may contain a complete OpenAPI document, a component collection, or a standalone schema. Referenced schemas retain named identity across repeated uses, aliases, and recursive properties. Missing, unreadable, malformed, or incompatible targets and reference-only cycles report the referring source URI, line, and column.

OpenAPI 3.1 schemas follow the OpenAPI base dialect or JSON Schema 2020-12. `$id` establishes a schema resource and rebases relative schema references. JSON Pointer fragments resolve within the selected resource, while `$anchor` and static references to `$dynamicAnchor` identify named schema locations. Identifiers already registered in loaded documents resolve without a download, even when the identifier is an HTTPS URI. Parameter, response, and other OpenAPI Reference Objects remain document-relative. Examples, defaults, and extension data do not establish schema resources. OpenAPI 3.0 retains document-relative resolution. Custom schema dialects and dynamic `$dynamicRef` evaluation are rejected with explicit diagnostics.

Each complete OpenAPI document selects its own schema rules, including when references cross between 3.0 and 3.1 documents. A 3.1 document uses its own `jsonSchemaDialect` or defaults to the OAS base dialect; supported schema-level `$schema` declarations override that default. Bare schemas and component collections retain the referring schema's fallback dialect. See [OpenAPI schema dialect selection](https://spec.openapis.org/oas/v3.1.0.html#specifying-schema-dialects).

In OpenAPI 3.0 schemas, every sibling of `$ref` is ignored, including annotations, properties, and discriminator mappings. Ignored content cannot introduce dependencies or schema resources. This follows the [OpenAPI 3.0 Reference Object rules](https://spec.openapis.org/oas/v3.0.3.html#reference-object).

OpenAPI 3.1 `$ref` siblings are conjunctive: referenced fields and requirements remain in effect alongside local properties and constraints. Normalized documents express this through `allOf`. Conversion combines supported constraints, and incompatible or unrepresentable intersections produce source-located errors rather than choosing one constraint. Referenced inline schemas are promoted once, so their original uses, anchors, pointer aliases, and recursive properties share a model type. Declared and promoted component names are reserved before allocating inline object or union names. Inline names retain their existing spelling when available; collisions receive deterministic numeric suffixes starting at `2`, preserving both models and their references.

Name reservations compare the UpperCamelCase spelling used by language emitters, including case and separator normalization. For example, a declared `cat` reserves the generated name `Cat`, so a distinct imported `Cat` becomes `Cat2`. Original component keys and explicit language naming overrides retain their existing behavior.

Canonical model names do not change implicit discriminator wire values. An imported `Cat` renamed to `Cat2` still uses `"Cat"` on the wire. When a named variant is renamed, normalization records a complete discriminator mapping for the reachable named alternatives, including unchanged variants. Explicit mappings remain authoritative. Values are inferred from original component names, preserving case and punctuation, rather than names allocated to anonymous schemas. Conflicting inferred values within a hierarchy require explicit mappings and produce a source-located diagnostic. This uses the existing dependency graph without importing otherwise unreachable variants.

Discriminator mapping targets first match exact, case-sensitive component names in the document containing the discriminator. All other string values resolve as schema URI references, including extensionless paths such as `cat` and query-only references such as `?schema=cat`. They follow the schema's effective base URI and dialect rules, retain explicit wire values, and capture dependencies even when a subtype is reachable only through its mapping. Non-string, unresolved, malformed, and incompatible targets report errors at the mapping's source location instead of becoming unresolved model names.

Schemas containing only `nullable` and annotations remain unconstrained scalar `any` values, with the requested nullability. `nullable` alone does not create an empty object model. This preserves existing OpenAPI 3.0 and 3.1 type inference while keeping nullability constraints in composed schemas.

OpenAPI 3.1 references may target boolean `true` schemas, including standalone documents and nested schema locations. They normalize to the existing empty-schema representation and retain canonical identity, source locations, requiredness, and the existing empty-schema nullability convention. Referenced parameters may also contain `schema: true`. Boolean schema reference targets remain invalid under OpenAPI 3.0 rules. References to `false` schemas report an explicit unsupported-feature diagnostic; they are never widened to unconstrained values. Existing boolean keyword forms such as `additionalProperties: true` and `additionalProperties: false` remain supported.

Canonical named references preserve the effective schema's nullability, including `nullable: true` and `type: [object, 'null']`. Promoting an inline schema, following an alias chain, or using a single-reference `allOf` keeps the same nullable type without duplicating the model. A property's requiredness remains independent of whether its value may be null. Nullable unions with one payload branch and a `type: 'null'` branch retain the same payload type after promotion, including named aliases and recursive inline objects. They use IR nullability rather than an unrestricted `any` alternative. Nullability combines the effective `type`, supported `nullable`, `enum`, `const`, and composition assertions: null must satisfy every applicable assertion. In particular, an enum or constant excluding null keeps a nullable type declaration non-null at its uses. `anyOf` accepts null when at least one branch does; `oneOf` accepts it only when exactly one branch does.

Bounded null-union reductions also apply wrapper constraints. An object-constrained `Item | null` reduces to non-null `Item`, and `oneOf` with `string | null` and a null-only branch reduces to non-null string. Unchanged payloads retain their canonical references. Narrowing a nullable target uses the wrapper's model identity and leaves the target declaration unchanged. Unsupported intersections, indeterminate null acceptance, multiple payload alternatives with a null-only branch, and reductions requiring recursive union expansion report source-located errors. A remaining null-only alternative is never emitted as unrestricted `any`.

Within composition, each operand's `nullable` modifies only its own explicit `type` before intersection. For example, `type: string` with `allOf: [{type: string, nullable: true}]` remains non-nullable; every operand must accept null for the resulting type to accept it. A nullable referenced declaration stays nullable when a separate wrapper excludes null. An intersection whose only remaining type is null reports an unsupported-case diagnostic instead of becoming an arbitrary value.

For OpenAPI 3.1 nullability analysis, `then` and `else` have no effect without an `if` in the same Schema Object, and a lone `if` imposes no restriction. Composition keeps these boundaries: an `if` in one operand cannot activate a `then` in another. Active conditional or `not` assertions whose effect on null acceptance is unsupported produce source-located errors when no other assertion definitively excludes null. Unconstrained schemas retain their existing fallback, and indeterminate results cannot authorize null-union reductions. General conditional schema evaluation remains unsupported.

Reference wrappers whose effective contract is unchanged reuse the canonical type before inline model allocation, including redundant `nullable` annotations and single-reference `allOf` wrappers. This uses dialect-aware conjunction analysis; it does not discard nullable assertions generally. Retained aliases do not introduce discriminator subclasses.

Promoted parameter schemas retain effective defaults, constants, and supported validation while type references remain canonical. Parameter annotations, encoding, and requiredness stay local to the parameter, including defaults such as `0`, `false`, and `20`.

Redeclaring an inherited property with only documentary changes preserves `allOf` inheritance when its effective type, constraints, and requiredness are unchanged. Compatibility ignores only `description`, `summary`, `title`, `example`, `examples`, `externalDocs`, and `$comment` at schema locations, including nested schemas and resolved aliases. Defaults, deprecation, read/write flags, discriminator metadata, Sunday extensions, and unknown metadata remain significant; literal values inside enums, constants, defaults, and extensions are compared unchanged. Child documentation remains in the normalized and effective schemas without changing the parent declaration. Child IR models retain only local fields, and inherited properties follow each emitter's existing representation without duplicate declarations. Representable inherited refinements retain the parent relationship and canonical declaration type. These include scalar enum subsets and constants, supported validation bounds, defaults, requiredness, and nullability. Child property entries carry their effective restrictions by wire name; emitters share inherited-field analysis to avoid duplicate storage or constructor parameters and validate child restrictions during decoding. Structural refinements and recursive comparisons that cannot establish compatible storage retain the existing flattening behavior; incompatible intersections still fail with a source location.

This documentary compatibility also applies inside inherited `anyOf` and `oneOf` branches, including nullable unions. Intersections require the same union keyword, the same number of branches, and equivalent contracts at each branch position. Later operands override supplied documentary annotations recursively at schema locations; omitted annotations remain inherited. Matching canonical references stay references, including recursive uses inside matching nested `allOf` wrappers. Documentary changes on wrappers and reference uses are compared structurally before resolving targets, so they do not expand the recursive declaration being composed. Different wrapper structures still require effective-schema comparison and retain its recursion guards. Branch reordering, deduplication, and general union-intersection evaluation remain unsupported; contract differences retain source-located intersection diagnostics.

The same annotation merging applies when `allOf` operands repeat a recursive property or another supported schema-valued keyword. Changing documentation on matching direct references or matching nested wrappers preserves their canonical type without expanding the recursive target. Supplied annotations override earlier ones, omitted annotations remain inherited, and parent declarations stay unchanged. Actual refinements and unproven recursive intersections continue through the existing constraint handling and source-located diagnostics.

Annotation-bearing aliases retain their own declaration identity. Descriptions, examples, deprecation, and read/write annotations apply through that alias; naming or promoting its target does not apply those overrides to original or direct target uses.

Numeric composition interprets each operand using its own schema dialect. OpenAPI 3.0 boolean `exclusiveMinimum`/`exclusiveMaximum` modifiers are combined with their associated bounds; OpenAPI 3.1 numeric exclusive bounds remain supported during composition. Equal boundaries retain exclusivity, stronger inclusive bounds supersede weaker exclusive bounds, and empty intervals produce source-located errors. The existing IR validation projection is preserved: explicit `minimum`/`maximum` constraints are exported, while exclusive-bound enforcement is not added to language validators by this conversion change.

An OpenAPI 3.0 exclusivity modifier set to `false` has no effect and does not require a corresponding bound. A modifier set to `true` still requires its associated `minimum` or `maximum`; malformed modifiers and missing required bounds retain source-located diagnostics.

Arbitrary Schema Object annotation properties are preserved in normalized documents and ignored for reference discovery. Names such as `schema`, `content`, or `openapi` do not make an otherwise valid schema an incompatible target. References to objects known to occupy incompatible OpenAPI locations still fail.

HTTP loading follows up to five redirects and retains the final retrieval URI as the document base. Schema references, resource identifiers, and redirect locations use RFC 3986 URI resolution; query-only references replace the query while retaining the document path. Repeated path slashes and existing percent escapes are preserved, so `/schemas//item` and `/schemas/item` remain distinct resources. HTTPS-to-HTTP redirects, authenticated URLs, and retrieval schemes other than `file`, `http`, and `https` are unsupported. Defaults are a 10-second connection timeout, a 30-second response timeout, and a 16 MiB document limit. Each loading session revalidates remote documents using ETag/Last-Modified when available. Successfully loaded content is cached under the requested URL, the effective URL, and observed intermediate redirect URLs, allowing later offline builds to reference any of them. Online failures fail conversion; offline mode uses cached documents and reports a cache miss when content is unavailable. Existing version-one cache entries remain readable; online revalidation adds any missing redirect aliases.

Before each HTTP request, including redirects, the default loader resolves the destination and rejects any non-public address in the result. This includes loopback, private, link-local, shared/CGNAT, multicast, reserved, and non-global address ranges in IPv4 and IPv6, including embedded IPv4 addresses. Empty or failed DNS resolution fails retrieval, and waiting for DNS is bounded by the request timeout. Configured proxies are also rejected by default because they can resolve destinations independently. Trusted specifications can opt into private destinations and configured proxies with `OpenApiReferenceOptions.allowPrivateNetwork`, the CLI's `--openapi-allow-private-network`, or Gradle's `openApiAllowPrivateNetwork`. This is a broad network opt-in; the existing URI, authentication, redirect, and size restrictions still apply. Offline and captured-document loading make no DNS or HTTP requests and do not require this opt-in.

These checks are DNS preflight validation, not connection pinning. Java 21's HTTP client resolves independently when connecting, so DNS changes between validation and connection remain a limitation. Builds that process untrusted specifications should also enforce network egress restrictions. Injected document loaders own their transport policy.

Remote documents cannot reference local files, even when private-network access is enabled or the local document is already loaded, cached, or captured. This boundary uses effective retrieval origins after redirects; schema `$id` values do not grant local-file access. Registered embedded resources with `file:` identifiers still work when they require no local-file access. Local specifications retain local-to-local and local-to-remote reference support. Violations identify the referring `$ref` or discriminator mapping's source location without reading the local target.

CLI export and generation commands accept `--openapi-reference-cache-dir` (default: `~/.cache/sunday-generator/openapi`), `--openapi-offline`, and `--openapi-allow-private-network` (disabled by default). For example:

```shell
sunday ir --openapi-reference-cache-dir .sunday-cache -out api.ir.yaml api.yaml
sunday ir --openapi-reference-cache-dir .sunday-cache --openapi-offline -out api.ir.yaml api.yaml
sunday ir --openapi-allow-private-network -out api.ir.yaml trusted-internal-api.yaml
```

The library exposes `OpenApiReferenceOptions`, `OpenApiDocumentLoader`, and `OpenApiReferenceResolver`. The resolver returns normalized content and captured source documents. `OpenApiDocumentSnapshot` persists those documents for subsequent conversions that must use exactly the same inputs. Existing converter and exporter calls use the default loader; injected loaders can provide captured documents without network access. See the [implementation guide](openapi-reference-implementation.md) for shared schema traversal, conversion-local analysis, and test support.

Gradle's `openApiReferenceCacheDirectory` defaults to `caches/sunday/openapi` beneath Gradle User Home. Gradle `--offline` also applies to OpenAPI retrieval. `openApiAllowPrivateNetwork` defaults to `false` and is a discovery task input. Discovery for generations containing OpenAPI runs on each build, resolves the transitive dependency graph, and captures source content before grouping or generation. The generation task remains cacheable: unchanged content leaves it up to date, and changes to referenced content invalidate it. Capture manifests use relative local paths when the base and target share a filesystem root. Files on different Windows drives, UNC shares, or filesystems retain absolute file URIs and keep those locations when the project moves. Both forms use the existing version-one manifest, excluding HTTP validators and retrieval timestamps. Discovery task outputs are not build-cacheable: their source indexes contain absolute paths, and a fresh checkout has no previous index to track transitive inputs. This applies to RAML, OpenAPI, and AsyncAPI, including shared sources outside a module, parent-directory references, symlinks, and external files. RAML and AsyncAPI discovery still supports local up-to-date checks using the previously discovered inputs. Generation and compilation remain eligible for build-cache reuse; configuration caching is unchanged. Empty source sets skip discovery and generation with `NO-SOURCE`. Removing the last specification cleans previous outputs (which Gradle reports as successful work); subsequent empty builds skip, and adding a source enables generation again.

```kotlin
sundayGenerations {
  create("client") {
    openApiReferenceCacheDirectory.set(layout.projectDirectory.dir(".sunday-cache"))
    // Enable only when the specifications and their dependencies are trusted.
    openApiAllowPrivateNetwork.set(true)
  }
}
```

See [Sunday IR Emitter Readiness Audit](ir-emitter-readiness-audit.md) for the current stabilization checklist before IR-to-code emitter migration.

See [OpenAPI 3.1 IR Exit Audit](openapi-ir-exit-audit.md) for the OpenAPI frontend closure criteria and deferred feature list.

See [AsyncAPI IR Exit Audit](asyncapi-ir-exit-audit.md) for the AsyncAPI frontend closure criteria and deferred feature list.

## Source Fragment Composition

Source frontends may produce `GeneratedApiFragment` values before final code generation. A fragment wraps a source-produced `GeneratedApi` plus composition identities for the API, services, operations, models, and problems. `GeneratedApiComposer` merges fragments with the same API identity into one coherent `GeneratedApi`.

Composition identity follows the Sunday source rules:

- explicit `x-sunday-*` identity fields win
- native source ids are the first fallback, such as OpenAPI `operationId`
- deterministic generated ids are the final fallback
- default-derived collisions are errors with diagnostics naming the override to add, such as `x-sunday-apiId`, `x-sunday-service`, `x-sunday-operationId`, or `x-sunday-modelName`

OpenAPI source fragments currently map `x-sunday-apiId`, `x-sunday-service`, and `x-sunday-operationId` into fragment identity metadata. RAML source fragments map equivalent `sunday.apiId` and `sunday.operationId` annotations, and existing `sunday.group` values normalize into service identities.

This composition boundary lets OpenAPI and AsyncAPI describe different parts of the same API while preserving one generated service/client surface when API and service identities line up.

The AsyncAPI reader maps subscribe operations as event-stream responses on composed services and publish operations as request-only message sends. It currently covers API identity, service identity, operation identity, channel operations, JSON message payload media, object payload models, message headers, component schema refs, operation/message documentation, message examples, arrays, enums, maps, nullable unions, validation constraints, wire-name preservation, servers, security requirements, security schemes, and server/channel/operation bindings. Broader protocol-specific binding interpretation remains source-reader follow-up work.

Composition keeps the first fragment's API-level metadata by default and fills missing metadata such as `auth`, `jaxrs`, `protocol`, `media`, targets, tags, and documentation from later fragments. When services merge by identity, service-level metadata such as `baseUri`, `auth`, `jaxrs`, `protocol`, `media`, and documentation is also preserved from the first fragment that provides it.

## Top-Level Fields

- `irVersion`: Current format version. Version `3` is the supported version.
- `name`: API name.
- `source`: Source specification metadata, including `kind` and `location`.
- `services`: Generated service declarations and operations.
- `models`: Generated model declarations.
- `problems`: Problem type declarations.
- `auth`, `media`, `policy`, `targets`, `tags`, and `documentation`: Optional shared metadata.

## Request body presence

Request payloads carry `required` separately from schema nullability. OpenAPI request bodies default to optional when `required` is omitted; `required: false` has the same meaning. The IR field defaults to `true` for compatibility with existing RAML, AsyncAPI, and saved IR payloads. Optional HTTP bodies may be omitted without sending a JSON `null` or an empty object.

## Documentation

Every major IR level may carry `documentation` with `summary` and/or `description` when the source specification provides it. This includes APIs, services, operations, parameters, request payloads, responses, models, model properties, and problems.

## Tags

APIs may carry source-declared `tags`, each with a name and optional documentation. OpenAPI tags may set `x-sunday-service-group: true`, which maps to `GeneratedTag.serviceGroup` and marks that tag as an explicit service grouping tag. `GeneratedOperation.tags` carries operation tag references as source-fidelity metadata. The `-services-from-tags` option remains a broad convenience mode that treats every operation tag as a service grouping tag; without that option, OpenAPI service grouping only uses tags marked with `x-sunday-service-group: true`. Other tag metadata, such as `x-sunday-policy` and `x-sunday-jaxrs`, does not imply service grouping. OpenAPI `x-sunday-exclude` may be set to `true`, `client`, or `server` on tags, operations, parameters, and request bodies. Target-specific exclusions are applied only when source conversion is running for a known target; standalone IR export only applies global `true` exclusions.

## Lifecycle Metadata

Operations, parameters, models, and model properties may carry `deprecated` when the source marks them deprecated. Model properties may also carry `readOnly` and `writeOnly` so client and server emitters can preserve source access semantics without re-reading the source document.

## Names

IR identifiers use generated-code-friendly names. When that identifier differs from the source wire name, the IR entry carries `serializationName` with the original source name. This lets generators expose ergonomic names such as `pageSize` and `xTraceId` while still encoding `page-size` and `X-Trace-Id` on the wire.

## Validation

Model properties and operation parameters may carry a `validation` map. RAML scalar and container constraints are preserved as string values, including bounds such as `minimum`, `maximum`, `minLength`, `maxLength`, `pattern`, `minItems`, `maxItems`, and `uniqueItems`.

Required query and header parameters with a single source literal may carry `constantValue`. Emitters can use this to inject required fixed header/query/security values without exposing them as user-supplied method parameters.

Parameter `defaultValue` values are preserved as YAML scalars, arrays, or objects. This keeps typed client defaults durable for booleans, numbers, enums, arrays, and object values; target emitters that need string defaults, such as JAX-RS `@DefaultValue`, derive that representation during IR-to-code generation.

## Operation Payloads And Headers

Request payloads carry `mediaTypes` for the source request body content types. Request headers are represented as operation `parameters` with `location: "HEADER"`. Response headers are represented on each response as `headers`, using the same generated parameter shape as request headers.

File payload shapes are represented as scalar type refs with `name: "file"` so later emitters can map them to target-native binary payload types.

Anonymous operation-local shapes are preserved as generated models with `scope`. Scoped models identify their owning `service`, `operation`, and `usage` (`PARAMETER`, `QUERY_STRING`, `REQUEST_BODY`, or `RESPONSE_BODY`), plus the generated parameter `name` or response `status` when applicable. Type references to these models carry the same scope, so later emitters can reproduce operation-local names such as `FetchProjectStateQueryParam`, `FetchProjectQueryString`, `FetchProjectRequestBody`, and `FetchProjectResponseBody` without relying on AMF synthetic names like `schema`.

## Operation Transport

Services may carry `baseUri` plus `baseUriParameters` for URI template variables. Base URI parameters use the same generated parameter shape as operation parameters, including generated names, `serializationName`, defaults, validation, examples, and documentation.

Operation parameters may carry `encoding` with `style`, `explode`, `allowReserved`, and `allowEmptyValue` when the source specification exposes those wire-format controls. RAML does not support every encoding field directly, but the IR contract preserves them for OpenAPI 3.1 and any source reader that can provide them.

Operations may carry `queryString` when the source models the entire query string as a structured object instead of individual query parameters. This is source-fidelity metadata for future frontends and emitters; current query parameters still use normal operation `parameters`.

Request bodies and responses keep the historical top-level `type` and `mediaTypes` for the first payload alternative. When different media types use distinct schemas, `payloads` carries each distinct payload type with the media types and examples that belong to that type. Media types sharing the same schema are grouped into the same payload alternative.

## Protocol Metadata

APIs, services, and operations may carry `protocol` metadata for non-HTTP source transports. `protocol.servers` preserves source server names, URLs, protocol names, protocol versions, server variables, server auth, server bindings, and documentation. Services may still expose the first resolved server URL as `baseUri` for targets that need one transport endpoint.

`protocol.bindings` preserves source binding objects with a `kind` (`SERVER`, `CHANNEL`, `OPERATION`, or `MESSAGE`), protocol key such as `kafka`, and raw YAML-compatible `values`. This keeps AsyncAPI binding data durable without forcing the IR to model every protocol-specific binding shape up front.

## Auth And Target Metadata

An explicit OpenAPI `security` declaration sets `auth.securityOverride: true`, including when its requirement list is empty. Omitted operation security inherits the service or API requirements. `security: []` produces an override with no requirements, while `security: [{}]` preserves one empty requirement alternative; an empty alternative alongside named requirements permits anonymous access. Non-empty declarations replace inherited requirements. The override flag survives YAML round trips and composition and defaults to `false` for existing IR documents. Zanzibar-only metadata does not override inherited security requirements.

Each requirement's `permissions` map retains required OAuth/OIDC scopes or role names under the exact scheme name. Schemes within one requirement are conjunctive; separate requirements are alternatives. Empty permission lists are omitted from the map. OpenAPI schemes also preserve `openIdConnectUrl` and `oauthFlows`, keyed by flow name, with `authorizationUrl`, `tokenUrl`, `refreshUrl`, and advertised `scopes`. These fields default to empty/null for existing IR documents. See [OpenAPI security enforcement](openapi-security-enforcement.md) for opt-in server evaluation and credential bindings.

AsyncAPI 2.x requirement maps and 3.x inline/reference security objects normalize to these same named requirements. In 3.x, scheme `scopes` become required permissions, while OAuth flow `availableScopes` become advertised metadata in IR `oauthFlows.scopes`. AsyncAPI 2.x reads advertised metadata from flow `scopes`. Local security references retain component binding names; equivalent inline authentication definitions receive stable `inline_<sha256>` names independent of required permissions. Applicable server and operation requirements are conjoined during conversion. External AsyncAPI security references are rejected explicitly. HTTP API keys preserve their exact header, query, or cookie wire names.

Auth metadata preserves source scheme names in `schemes`, resolved security requirement alternatives in `requirements`, and explicit security scheme transport parameters in `securitySchemes`. Security schemes preserve their source `type`, HTTP `scheme`, and `bearerFormat` when present. Security scheme header, query, and cookie parameters use the same generated parameter shape as operation parameters, so requiredness, wire names, validation, constant values, and documentation survive into IR. Security schemes may also carry a structured `queryString` type reference; anonymous security query-string models use `scope.usage: "SECURITY_QUERY_STRING"` with the owning `securityScheme`. OpenAPI `x-sunday-zanzibar` and RAML `sunday.zanzibar` map into `auth.zanzibar`; operation values overlay inherited API values. Zanzibar user extraction metadata is carried in `auth.zanzibarUserSource`, currently with a JWT source that lists ordered claim names and an explicit `principalFallback` flag. Principal fallback is strict opt-in; absent user-source metadata leaves platform defaults in place.

Operations, OpenAPI path items, and OpenAPI tags may declare `x-sunday-policy`; RAML resources and methods use `(sunday.policy)`. Each declaration contains `all`, `client`, `server`, and optional `profiles.<name>` scopes. Each scope contains `timeout`, `retry`, `circuitBreaker`, and `rateLimit`. Flat policy fields, `clientRateLimit`, `serverRateLimit`, and `source` are rejected.

```yaml
x-sunday-policy:
  all:
    timeout: PT5S
  client:
    rateLimit: {value: 3, window: PT1S}
  server:
    rateLimit: {value: 7, window: PT1S}
  profiles:
    internal:
      client:
        retry:
          maxRetries: 1
          retryOn: [java.io.IOException, {problem: unauthorized}]
          abortOn: {problem: forbidden}
```

Within each declaration, values resolve in this order: `all`, selected role, selected profile `all`, selected profile role. More-local declarations override inherited ones in tag → path → operation order, including a local shared value overriding an inherited role value. Missing members inherit; `false` disables an inherited policy. Exception lists replace inherited lists and `[]` clears them. Peer tag declarations merge independent members and reject conflicting values. Profiles are selected explicitly using `profile`; an unselected profile contributes no values.

IR retains these scopes and an ordered `inherited` list of prior declarations. Each policy setting contains `enabled` and a typed `value`; disabled settings have no value. Durations store exact `seconds` and `nanos`. Failure selectors store exactly one of a native `className`, a generated `problem` name, or a `status` object containing inclusive `first`/`last` bounds. Source integers select exact statuses; strings such as `5XX` and `"500-599"` normalize to intervals. Source durations accept ISO-8601 and `PT{n}MS` literals; numeric members accept numbers or numeric strings. Unknown members and malformed values are rejected, including those in unselected scopes.

Kotlin/JAX-RS Quarkus resolves the selected environment into native SmallRye/MicroProfile annotations. Server resource adapters place enforcement on concrete resource methods, leaving delegates free of duplicate enforcement. `retryOn`/`abortOn` and `failOn`/`skipOn` accept one selector or a mixed list. HTTP status selectors explicitly opt Quarkus client operations into one generated `@ApplyGuard` boundary; class-only output remains unchanged. See [status policy semantics and supported combinations](environment-aware-generation.md#http-status-selectors-for-quarkus-clients). Native `skipOn` classifies matching failures as successful circuit-breaker outcomes; it does not remove them from the rolling window. Generated problem references must resolve to exception types.

APIs, services, tags, and operations may carry `jaxrs` metadata for Quarkus/JAX-RS parity. Operation metadata includes `asynchronous`, `reactive`, mode-specific `sse` and `jsonBody` flags, and requested JAX-RS `context` parameters. RAML supports `sunday.jaxrsContext`, `sunday.jaxrsContext.client`, and `sunday.jaxrsContext.server`. OpenAPI supports `x-sunday-jaxrs.context` entries as strings for both targets or objects such as `{type: routingContext, target: server}`. API, service, and tag metadata may include `restClient` metadata for Quarkus REST Client output: `configKey`, `oidcClient`, and `providers`. In aggregated JAX-RS client output, only API-level `restClient` metadata is lowered onto the registered aggregate client; tag/service metadata remains available for non-aggregated service client generation. This metadata is target-specific source metadata, not a recommendation that non-JAX-RS clients expose these concepts.

## Scoped Security Bindings

Wire requirements and environment bindings are independent. `GeneratedSecurityScheme.bindings` stores
`x-sunday-security` on a security scheme. RAML uses `(sunday.security)` on its security scheme.
`GeneratedAuth.selection` stores the same extension on an API, path/resource/channel, or operation.
Both use the typed `GeneratedEnvironment` scopes and declaration lineage described for policies. These scopes are retained in IR version 3.

```yaml
components:
  securitySchemes:
    identity:
      type: oauth2
      flows:
        authorizationCode:
          authorizationUrl: https://identity.example/authorize
          tokenUrl: https://identity.example/token
          scopes: {items:read: Read items}
      x-sunday-security:
        server:
          provider: trusted-issuer
        profiles:
          internal:
            client:
              provider: service-identity
              flow: clientCredentials
              tokenUrl: https://identity.internal/token
          external:
            client:
              provider: application
              flow: authorizationCode
security:
  - identity: [items:read]
```

Client bindings select an application `provider`, a `flow` (`clientCredentials`, `authorizationCode`,
`external`, or `static`), and optional `discoveryUrl`, `authorizationUrl`, `tokenUrl`, `refreshUrl`,
`audience`, and `resource`. Server bindings accept a validation `provider` only. Missing flow means
`external`; a plain bearer declaration never implies token acquisition. OAuth flows can inherit
endpoints from standard OAuth/OIDC scheme metadata. Unsupported flows require an application provider.
Client secrets, authorization codes, refresh tokens, and token caches do not belong in the specification.
Unknown or malformed binding members are errors, including members in unselected profiles.

Use an explicit generation `profile` whenever bindings declare profiles applicable to the selected role.
Endpoint overrides in application provider configuration affect acquisition only; they cannot select
another profile or replace separately configured issuer/audience trust. More-local declarations override
inherited declarations. Within each declaration, resolution follows shared, role, profile-shared,
profile-role order.

The client resolver requires every scheme in a chosen AND requirement to have a usable provider and
compatible wire transport. It chooses the sole usable alternative. If more than one alternative is usable,
including an anonymous alternative, select one explicitly with a complete requirement map:

```yaml
x-sunday-security:
  profiles:
    external:
      client:
        alternative: {identity: [items:read], apiKey: []}
```

Scopes participate in selection, so alternatives using the same scheme with different scopes remain
separate. An empty map selects the anonymous alternative when one is declared. Standard `security: []`
remains public. An operation's wire-security override does not discard inherited provider-selection
metadata. Composition captures each fragment's effective authentication before merging defaults and
rejects conflicting definitions for the same logical scheme.

`GeneratedApi.projectEnvironment(context)` projects policies to the selected role/profile. Client
projection retains every applicable client security profile needed by configuration factories and removes
server-role bindings. Server projection continues to resolve the selected validation-provider profile.
Wire requirements, scopes, and standard scheme endpoints remain unchanged. See
[client configurations](client-configurations.md) for runtime profile selection.

## Examples

Parameters, request payloads, responses, models, and model properties may carry `examples`. Each example may include `name`, `mediaType`, `value`, `strict`, and `documentation`. Example values are serialized as YAML scalar, array, or object values so source examples remain available to every IR-to-code generator.

## Problems

Problem declarations carry the source problem key as `sourceName`, optional source metadata, the problem `typeUri`, status/title/detail metadata, and `statusBindings`. For RAML and OpenAPI `x-sunday-problem*` extensions, `typeUri` is resolved from `problemBaseUri`, `problemUriParams`, and the API server URL when the source provides enough information; `sourceName` remains the original source problem code for operation references and naming. Library-defined problems keep the defining source unit in `source.location` so later emitters can preserve package/module placement rules. Their `payload` describes the generated problem payload type, `application/problem+json` media type, and concrete payload fields. The payload field list includes the standard problem fields `type`, `title`, `status`, `detail`, `instance`, followed by source-defined custom fields. The legacy `fields` list remains the custom field subset for generators that only need extension fields.

The `detail` property in `sunday.problemTypes` and `x-sunday-problemTypes` is optional. When present, it supplies the default detail for a generated problem. Callers can omit the constructor/initializer argument to use that default, or supply a detail for a particular occurrence. Without a declared default, omitting the argument leaves the problem without a detail. The standard payload `detail` field is optional in either case.

The OpenAPI reader maps `x-sunday-problemBaseUri`, `x-sunday-problemUriParams`, `x-sunday-problemTypes`, `x-sunday-problems`, and `x-sunday-nullify` into the same IR fields used by RAML Sunday annotations.

### Problems declared as schemas

A source object hierarchy whose root name ends in `Problem` and declares `type`,
`title`, and `status` remains a normal `GeneratedModel` inheritance graph. Its
properties, including `allOf` refinements and constant values, retain their schema
validation rules. Kotlin, Swift, and TypeScript generate runtime problem types.
Python keeps the Pydantic payloads in their model module and adds catchable exception
companions in a module with `_problems` appended (for example,
`api.models_problems.QueuedProblem` wraps `api.models.QueuedProblem`). Python
exception companions inherit from their parent exceptions and expose typed extension
properties through `payload` and read-only accessors. An explicitly nullable payload
`type` is preserved in Python; the exception's `type` accessor returns `about:blank`
when no URI is present.

An optional schema `type` must explicitly declare `default: about:blank`, and that
value must satisfy its constraints. Generation fails otherwise, including for
unreferenced models and model/problem-only output. Decoders apply this default only
when the field is absent; an explicit value is still validated against the schema.
Explicit null is rejected when the property is nonnullable. These rules apply to
Kotlin, Swift, TypeScript, and Python, for both client and server generators.

A reusable base Problem can therefore declare an optional `type` with that default.
Status-based descendants can inherit it, optionally restricting the URI to
`about:blank`. A custom descendant that restricts `type` to another URI must make
`type` required. A default or constant does not permit omission of a required wire
field, even when its constructor supplies that value as a convenience.

A fixed custom `type` URI enables automatic Sunday client registration. Standard
`about:blank` problems are not registered to one schema globally: their semantics
come from the HTTP status. Clients use the runtime's generic Problem for both an
explicit `about:blank` and an omitted `type`, preserving the received status, title,
detail, and extensions. Status-specific schema models remain available for explicit
construction and validation, including server and model/problem-only output.
Distinct response problems sharing a fixed custom URI fail validation in every
generation mode, including server and model/problem-only output, regardless of
output selection. `about:blank` is the sole exception to this custom URI conflict check.

OpenAPI schema `type` constants and defaults use the same base selection as
`x-sunday-problemTypes` and RAML `(sunday.problemTypes)`: the declaring document's
problem base URI, resolved against the first API server URI when relative; otherwise
the first server URI itself. Server variable defaults are expanded, with
`problemUriParams` taking precedence. Referenced schema documents inherit the
importing API's problem base unless they declare their own. A relative library base
is resolved against that inherited base. If the result remains relative, every
backend uses `-problem-base` (default `http://example.com/`) during generation.
URI resolution follows standard path resolution, so a trailing slash identifies a
base directory. Absolute URIs, including `about:blank` and URNs, remain unchanged.
Resolution precedes inheritance validation and client registration, and applies to
problem `type` discriminator mappings as well as constructor and wire constraints.
Ordinary model URI properties and problem extension URI values are unchanged.

Problems whose URI is selected at runtime require explicit transport registration. Constructors fill
fixed fields; decoders still reject conflicting wire values. HTTP Problem constructors
also expose inherited scalar schema defaults as overridable arguments, including
`detail` and extension properties. A descendant's default takes precedence over its
ancestor's default. Constants are initialized implicitly and remain read-only at
runtime. Constructor defaults do not relax required wire fields or replace explicit
null values; ordinary model constructor behavior is unchanged. Nullable extension
values remain JSON null, while absent optional non-nullable fields are omitted.
Kotlin/JAX-RS preserves these rules with Sunday, Zalando, and Quarkus problem
libraries, including the runtime parameter maps used by framework serializers.

#### Multiple problems for one response status

An error response can use an inline `anyOf`, or reference a named `anyOf` component,
whose alternatives reference concrete leaf problem schemas. Every alternative retains
its original `allOf` hierarchy, constructor defaults, constants, and wire validation.
Sunday clients register every alternative and dispatch using the body's fixed `type`
URI, independently of the shared HTTP status. Python raises the corresponding exception
companion; Kotlin and TypeScript preserve class inheritance, and Swift preserves the
problem protocols. Kotlin emits inline problem union interfaces as top-level models,
prefixed with their service name when sharing the service package, so model/problem
artifacts can compile independently of generated services.

```yaml
'404':
  description: Team or user not found
  content:
    application/problem+json:
      schema:
        anyOf:
          - $ref: '#/components/schemas/TeamNotFoundProblem'
          - $ref: '#/components/schemas/UserNotFoundProblem'
```

The supported shape is deliberately bounded:

- Use a flat list of non-null references to concrete leaf problem objects. Their
  ancestors can provide shared fields, defaults, and constants through `allOf`.
- Give each alternative a distinct fixed `type` URI (`const`, or a singleton enum).
  A shared base can fix `status: 404`; each leaf fixes its own `type` and `title`.
- Put validation constraints on the problem schemas, not on the union wrapper.
  Nested unions, mixed problem/non-problem alternatives, and non-leaf alternatives
  are outside this supported response shape.
- A discriminator is unnecessary. If supplied, use `propertyName: type` with an
  explicit mapping from each fixed URI to its corresponding alternative.

Recognized problem response unions that violate these rules fail generation with a
shape-specific diagnostic. Ordinary non-problem unions retain their existing behavior.

## Model Metadata

Object models may carry inheritance and discriminator metadata. `inherits` lists direct parent model references. Root discriminator models carry `discriminator`, and concrete child models carry `discriminatorValue` when RAML defines one. Child models declare only local properties; inherited parent properties remain on the parent model.

Externally discriminated root models carry `externallyDiscriminated`. Their discriminator value to model references are carried in `discriminatorMappings`. Model properties that are discriminated by a sibling wire field carry `externalDiscriminator` with the generated property name of that sibling discriminator field.

Enum models carry wire values in `values`. When the source provides explicit generated enum member names, such as OpenAPI `x-enum-varnames`, those names are preserved positionally in `enumValueNames`; otherwise emitters derive target-language identifiers from the wire values.

Derived enum members use `UpperCamelCase` in Kotlin and TypeScript, `lowerCamelCase` in Swift, and `lower_snake_case` in Python. Word detection recognizes punctuation/whitespace separators (including colons), camel-case transitions, and acronym boundaries: `BACKGROUND_TASK` becomes `BackgroundTask` / `backgroundTask` / `background_task`, and `HTTPServer` becomes `HttpServer` / `httpServer` / `http_server`. Digits stay attached to the preceding word; an uppercase token without separators is treated as a single word. Python prefixes digit-leading names and suffixes keywords and the reserved enum name `mro` with `_`. Existing explicit-name behavior is retained: Swift and TypeScript use supplied names verbatim, while Kotlin and Python normalize them to their enum style. Distinct values that normalize to the same member name fail generation with guidance to supply unambiguous `x-enum-varnames`.

Correcting enum member casing is a generated-source compatibility change, including Python's former uppercase members. Regenerate clients and update member references; wire values, JSON serialization, lookups, and tolerant fallback payloads are unchanged. Do not use a member's identifier (`name`) as a wire serializer.

An enum may opt into tolerant decoding by setting `unknownValue` to one of its declared wire values. OpenAPI and AsyncAPI map `x-unknown-value` to this field; RAML maps the `sunday.unknownValue` annotation. Emitters use the selected value's generated member name for a fallback arm that carries the unrecognized raw string and serializes that original string unchanged. Enums without `unknownValue` remain strict.

When a discriminator property uses a tolerant enum, the same `unknownValue` automatically enables a catch-all hierarchy variant. Discriminator mappings continue to describe exact known cases; they are not wildcard declarations. Known tags decode only their mapped subtype, while an unmapped string tag decodes the generated fallback with the original tag, declared root properties, and complete raw payload. Mapping the reserved `unknownValue` sentinel to a concrete subtype is a generation error.

Every model and problem declaration has a non-null `source` identifying its declaring document and defining source location, including declarations in the root document. The YAML reader expands an omitted declaration source from the enclosing document before composition; serialized declarations always include it. Explicit null sources are invalid. Named type references may omit `source` when unambiguous, or carry it to bind an imported or independently composed declaration. This allows IR to preserve duplicate declaration names across RAML documents and libraries without depending on AMF unit state during IR-to-code emission.

### Nominal scalar models

A `SCALAR_ALIAS` may set `nominal: true` to preserve its identity instead of being inlined as its underlying primitive. OpenAPI and AsyncAPI use `x-sunday-wrapper-type: true`; RAML uses `(sunday.wrapperType): true`. The underlying scalar is the single entry in `aliases`, with constraints in `validation`. Enum schemas retain their existing enum representation. `nominal` defaults to false and is omitted when false, so existing IR retains its previous behavior.

```yaml
name: BaseFactSid
kind: SCALAR_ALIAS
nominal: true
aliases: [{kind: SCALAR, name: string}]
validation: {pattern: '^sid:f:[A-Za-z0-9_-]+$'}
```

Swift emits a validating `RawRepresentable` struct; Kotlin emits a final data class with a delegating Jackson creator and scalar `JsonValue` getter. Kotlin wrappers and their unions expose static `fromString` methods so JAX-RS can bind path and query parameters without value-class name mangling. Python emits a `str`, `int`, or `float` subclass with a Pydantic core schema; boolean wrappers use a frozen value object because Python does not permit subclassing `bool`. TypeScript emits a Zod-branded scalar, a same-name parsing function, and an `isName` guard. Construction and decoding validate restrictions; encoding preserves the primitive wire representation. Litestar handlers bind primitive route parameters and convert them with Pydantic before invoking the service protocol, retaining nominal parameter types and reporting invalid values as HTTP 400.

`UNION` models may retain `unionMode: ONE_OF` or `ANY_OF`. An omitted value retains legacy union behavior. A union whose branches are nominal scalars with the same underlying representation preserves each branch's identity. `ONE_OF` validates every branch and requires exactly one match, rejecting zero matches and ambiguous values. `ANY_OF` and RAML unions select the first matching branch. Both encode the selected wrapper as its raw scalar. Ordinary unmarked scalar aliases and other union representations retain their existing behavior.

## Model Source Fidelity

Array type refs and array models may carry `collection: "SET"` when the source shape has unique item semantics. Scalar type refs may carry `format` when the source scalar format is needed to select target-specific scalar types.

Object models may carry `closed` when the source object disallows unknown properties. OpenAPI additional property semantics are represented as `additionalProperties`, with `allowed`, optional value `type`, optional `validation`, and optional `documentation`. Pattern properties are represented as `patternProperties`, each with a source regex `pattern`, value `type`, optional `validation`, optional scalar `allowedValues` from enum/const, and optional `documentation`. RAML pure pattern-property shapes may use `kind: "MAP"` with the map value type in `aliases`. OpenAPI 3.1 pattern-property shapes remain object models, including schemas without named properties, so key matching and closed-object restrictions are retained.

## Target Metadata

APIs, models, and model properties may carry `targets`, keyed by target id such as `kotlin`, `kotlinClient`, `kotlinServer`, `swift`, and `typescript`. Target entries preserve source annotations for package/module names, model package/module names, target type names, and implementation overrides. Imported RAML declaration models also inherit target defaults from their declaring library, so library-level model package/module annotations remain durable in IR.

Implementation overrides carry source `code` plus ordered `parameters` with `type` and `value`. Models may also carry `nested` metadata with the resolved enclosing type reference and nested name, and `patchable` for declarations representing partial updates. Materialized companions carry `patchOf`, a reference to their ordinary model; RAML annotations follow the same companion-generation rules as native annotations. Request bodies with content type `application/merge-patch+json` automatically derive and select companion patch declarations before serialization, independently of the HTTP method or a schema annotation. Other content alternatives retain their ordinary types. `x-sunday-patchable` (RAML `(sunday.patchable)`) also requests a companion when no merge-patch body references the schema. Projected properties carry `patchDeletionAllowed`, preserving the original member's deletion permission after `required` becomes false. Its false value is serialized explicitly; value nullability alone never grants deletion. Discriminator members in companion hierarchies instead carry `patchDiscriminator: true`, remain required and non-null, and do not carry `patchDeletionAllowed`. Companion discriminator mappings reference companion variants. Companions do not derive field exclusions from sibling variants. See [patchable models](patchable-models.md).

## Source And Codegen Boundary

Sunday IR is now the canonical boundary between source readers and code emitters.

Phase 1 defined the durable IR contract and source readers; the current codebase has also completed the IR-to-code migration for existing emitters.

- RAML -> IR uses AMF for RAML parsing and normalization, then maps through `RamlToGeneratedApi`.
- OpenAPI 3.1 -> IR uses the native YAML reader in `OpenApiToGeneratedApi`.
- AsyncAPI -> IR uses the native YAML reader in `AsyncApiToGeneratedApi`.
- All current codegen paths consume `GeneratedApi`: Kotlin/Sunday, Kotlin/JAX-RS, Swift/Sunday, and TypeScript/Sunday.

## CLI

Export RAML, OpenAPI, or AsyncAPI to IR. The source format is detected by default:

```bash
sunday ir -out api.ir.yaml api.raml
sunday ir -out api.ir.yaml api.openapi.yaml
sunday ir -out api.ir.yaml events.asyncapi.yaml
```

An explicit source format can be supplied when detection is ambiguous:

```bash
sunday ir -out events.ir.yaml --source asyncapi events.yaml
```

Multiple sources can be composed into one IR document when their Sunday API identities match:

```bash
sunday ir -out api.ir.yaml api.openapi.yaml events.asyncapi.yaml
```

Validate an existing IR file:

```bash
sunday ir --validate api.ir.yaml
```

### Inherited scalar restrictions

IR v1 model properties may include optional `allowedValues`, a list of permitted scalar wire values. Omitting the field (or setting it to null) means there is no additional restriction; an empty list permits no supplied value. A list can include JSON null, zero, and false as distinct values. Existing IR documents without this metadata remain readable. IR composition includes restrictions in model compatibility checks.

Python validates these restrictions before field coercion, including Python constructor names, wire aliases, and declared defaults. Discriminator literals retain Pydantic's variant selection and validate restrictions after literal validation. An omitted optional field without a default remains omitted; its internal `None` placeholder does not count as a supplied value. Kotlin Sunday patch models validate set payloads while preserving `none` and deletion operations. Patch parameters default to `none()` and never turn schema defaults into implicit updates. Ordinary requiredness/nullability checks do not replace the runtime's patch operation rules.

A child can retain an inherited enum or model declaration type while supplying property entries with stricter constraints. Frontends emit the effective child constraints, and emitters retain the ancestor storage declaration where the language requires it. Enum restrictions compare wire values, so tolerant enums remain tolerant in unconstrained uses and reject excluded values in constrained descendants. Supported scalar defaults apply when fields are omitted; requiredness and nullability remain separate. Inherited inline objects and unions also retain the declaring property's canonical type across aliases and ancestor chains. Swift formatted defaults use validated Foundation UUID, URL, Date, and base64 Data expressions. Timezone-free dates and times use UTC, date-only values use midnight, and time-only values use 1970-01-01. Defaults never replace explicit null or create implicit patch updates. Python inherited lists with `uniqueItems: true` remain lists; validation rejects structurally equal wire values before coercion, including nested objects and arrays, while keeping booleans distinct from numbers.

Generated SDK output can consequently differ from older betas: canonical wrappers no longer create synthetic subtypes, compatible refinements preserve parent APIs and enum types, child decoding enforces its restrictions, and resolved headers, stronger validation metadata, defaults, and collision-free model names remain supported. Retrieval policy, CLI options, reference caches, and snapshots are unchanged.

TypeScript hierarchies with tolerant enum discriminator codecs use ordinary unions so both decoding wire strings and encoding enum objects work with Zod 4.3.6. Each variant still validates its configured discriminator values; unconstrained tolerant enum uses retain their existing behavior.

TypeScript parameter validation follows scalar alias chains before applying constraints and optionality. Optional referenced filters remain omittable, and supplied values receive the referenced schema's supported validation.

### Python string patterns

Generated model fields and parameter adapters use Python’s `re` engine for schema patterns with look-around. In that engine, `$` can match immediately before a final newline. For example, `^(?=.*[A-Z])[A-Za-z0-9]+$` accepts `"Abc\n"` in Python. An ECMAScript validator rejects that value. For a strict end-of-input assertion in both engines, use `(?![\s\S])` in place of the final `$`.

Pydantic’s default Rust engine supports nested character classes. In `^[a[b](?=x)x]$`, the outer class contains the `(?=x)` characters, so `=` matches. To express a literal opening bracket followed later by look-ahead and a literal closing bracket, write `^[a\[b](?=x)x\]$`. This spelling accepts `ax]`, `bx]`, and `[x]` in both Python and Unicode-mode ECMAScript.

### OpenAPI 3.1 pattern properties

The native OpenAPI frontend preserves `patternProperties`, including referenced
and inline value schemas. `additionalProperties: false` forbids only keys that
are neither declared in `properties` nor matched by a pattern. Patterns use search
semantics, and every matching pattern applies, including to named properties.

Kotlin/Jackson, Swift decoding, TypeScript/Zod, and Python/Pydantic validate the
matching value types and emitted constraints. Closed schemas still reject
unmatched keys with null, scalar, array, or object values. Every target preserves
pattern-matched fields. The default `schema` preservation mode also retains
explicit `additionalProperties` fields. `-preserve-unknown-fields on` enables
implicit preservation; `off` suppresses catch-all storage. All modes enforce
closed schemas and value constraints. See
[dynamic model fields](unknown-fields.md) for configuration and model access.


## Server configurations

`GeneratedApi.servers` retains API-level declarations. `GeneratedService.servers` contains the effective
server list after operation/path/API inheritance; legacy `baseUri` and `baseUriParameters` remain available.
Servers retain names, variables (including defaults, allowed values, documentation, and wire names),
source retrieval locations, and `securityProfile`. AsyncAPI operations may include `serverAuth`, indexed
by server name, so factories can select complete server-plus-operation requirements without changing
legacy constructor defaults. Composition and environment projection preserve this metadata.

## Declaration ownership and placement

IR version 3 extends version 2 ownership provenance with unresolved `placementScopes`, original operation and problem `declarationUri` values, and service contribution membership. Composition retains individual model `placementDeclarations` so structurally identical inputs can resolve to different packages or modules. Service contribution records contain placement and operation locations. Deduplicated operations retain their individual `placementDeclarations`, including original references and lexical scopes; behavioral compatibility is checked separately from provenance, and reference identities are compared after placement. Source-qualified reference binding, enclosing declaration identity, and inferred discriminator dependencies are shared contracts rather than backend-local approximations.

`placementConfiguration` carries invocation defaults and relocations. Resolution happens for the requested language and role before symbol creation and output filtering. Excluded declarations still receive identities for consumers' imports. `ownerUris` and output categories continue to control emission independently. See [declaration placement](declaration-placement.md) for the public syntax and selector rules.

Operation `jaxrs.sseServerResponseMode` optionally selects the server SSE representation (`TYPED`, `OUTBOUND_EVENT`, or `RAW`). It is ignored by client generators and does not replace the response payload schema. See [server SSE modes](server-sse.md) for source annotations, target support, and composition rules.
