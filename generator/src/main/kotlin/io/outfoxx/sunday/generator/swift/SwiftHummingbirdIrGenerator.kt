/*
 * Copyright 2020 Outfox, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.outfoxx.sunday.generator.swift

import io.outfoxx.sunday.generator.GenerationContext
import io.outfoxx.sunday.generator.GenerationMode
import io.outfoxx.sunday.generator.genError
import io.outfoxx.sunday.generator.ir.GeneratedApi
import io.outfoxx.sunday.generator.ir.GeneratedCollectionKind
import io.outfoxx.sunday.generator.ir.GeneratedExceptionRef
import io.outfoxx.sunday.generator.ir.GeneratedModel
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedParameter
import io.outfoxx.sunday.generator.ir.GeneratedPolicyDuration
import io.outfoxx.sunday.generator.ir.GeneratedPolicyValues
import io.outfoxx.sunday.generator.ir.GeneratedProblem
import io.outfoxx.sunday.generator.ir.GeneratedProtocolBinding
import io.outfoxx.sunday.generator.ir.GeneratedService
import io.outfoxx.sunday.generator.ir.GeneratedSseServerResponseMode
import io.outfoxx.sunday.generator.ir.GeneratedStreaming
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.emit.GeneratedApiIndex
import io.outfoxx.sunday.generator.ir.emit.enabledFor
import io.outfoxx.sunday.generator.ir.emit.isNullableParameter
import io.outfoxx.sunday.generator.ir.emit.isSchemaProblem
import io.outfoxx.sunday.generator.ir.emit.referencedProblems
import io.outfoxx.sunday.generator.outputOrigin
import io.outfoxx.sunday.generator.swift.utils.SENDABLE
import io.outfoxx.sunday.generator.swift.utils.swiftIdentifierName
import io.outfoxx.sunday.generator.swift.utils.swiftTypeName
import io.outfoxx.swiftpoet.CodeBlock
import io.outfoxx.swiftpoet.ComposedTypeName
import io.outfoxx.swiftpoet.DeclaredTypeName
import io.outfoxx.swiftpoet.FunctionSpec
import io.outfoxx.swiftpoet.Modifier.PUBLIC
import io.outfoxx.swiftpoet.Modifier.STATIC
import io.outfoxx.swiftpoet.NameAllocator
import io.outfoxx.swiftpoet.ParameterSpec
import io.outfoxx.swiftpoet.TypeName
import io.outfoxx.swiftpoet.TypeSpec
import io.outfoxx.swiftpoet.TypeVariableName.Companion.bound
import io.outfoxx.swiftpoet.TypeVariableName.Companion.typeVariable
import io.outfoxx.swiftpoet.joinToCode
import io.outfoxx.swiftpoet.parameterizedBy

/** Emits route bindings against the same Swift model names and validators as the client. */
internal class SwiftHummingbirdIrGenerator(
  private val api: GeneratedApi,
  private val registry: SwiftTypeOutputRegistry,
  private val swiftType: (GeneratedTypeRef) -> TypeName,
  private val eventVariants: (GeneratedOperation, GeneratedTypeRef) -> List<SwiftEventVariant>,
  profile: String?,
  private val sseMode: GeneratedSseServerResponseMode,
  private val validation: (GeneratedTypeRef, String) -> CodeBlock?,
  private val problemType: (GeneratedProblem) -> TypeName,
  private val defaultLiteral: (Any, GeneratedTypeRef) -> CodeBlock,
) {
  private val index = GeneratedApiIndex(api)
  private val adapter = DeclaredTypeName("SundayHummingbird", "SundayHTTP")
  private val uploadType = DeclaredTypeName("SundayHummingbird", "SundayUploadBody")
  private val readerType = DeclaredTypeName("SundayHummingbird", "SundayRequestParameters")
  private val responseType = DeclaredTypeName("Hummingbird", "Response")

  private val emittedProblems by lazy { api.services.flatMap { it.referencedProblems(index) }.distinct() }
  private val generationContext = GenerationContext(GenerationMode.Server, profile)
  private val security = SwiftHummingbirdSecurity(api, generationContext)
  private val securityType = DeclaredTypeName("SundayHummingbird", "SundaySecurity")
  private val servicePolicies = mutableMapOf<DeclaredTypeName, List<CodeBlock>>()

  private val rateLimitedServices = mutableSetOf<DeclaredTypeName>()
  private val rateLimitType = DeclaredTypeName("SundayHummingbird", "SundayRateLimit")
  private val breakerServices = mutableSetOf<DeclaredTypeName>()
  private val breakerType = DeclaredTypeName("SundayHummingbird", "SundayCircuitBreaker")
  private val breakerStoreParameter =
    ParameterSpec
      .builder(
        "circuitBreakerStore",
        ComposedTypeName.composed(".any SundayHummingbird.SundayCircuitBreakerStore"),
      ).defaultValue("%T()", DeclaredTypeName("SundayHummingbird", "SundayMemoryCircuitBreakerStore"))
      .build()
  private val rateStoreParameter =
    ParameterSpec
      .builder("rateLimitStore", ComposedTypeName.composed(".any SundayHummingbird.SundayRateLimitStore"))
      .defaultValue("%T()", DeclaredTypeName("SundayHummingbird", "SundayMemoryRateLimitStore"))
      .build()

  fun generate(
    service: GeneratedService,
    name: DeclaredTypeName,
    group: String?,
    localTypes: List<TypeSpec>,
  ) {
    val delegateName = DeclaredTypeName(name.moduleName, "${name.simpleName}Delegate")
    val delegate =
      TypeSpec
        .protocolBuilder(delegateName)
        .addModifiers(PUBLIC)
        .addSuperType(SENDABLE)
        .addDoc("Application handlers for the generated routes.\n")
    val context = typeVariable("Context", bound(DeclaredTypeName("Hummingbird", "RequestContext")))
    val handler = typeVariable("Handler", bound(delegateName))
    val mount =
      FunctionSpec
        .builder("register")
        .addModifiers(PUBLIC, STATIC)
        .addDoc("Registers the service on the application's router.\n")
        .addTypeVariable(context)
        .addTypeVariable(handler)
        .addParameter("on", "router", DeclaredTypeName("Hummingbird", "Router").parameterizedBy(context))
        .addParameter("delegate", handler)
    val requirements = service.operations.associateWith { op -> security.policy(service, op) }
    val policies = requirements.values.filterNotNull().distinct()
    servicePolicies[name] = policies
    if (policies.isNotEmpty()) {
      mount.throws(true).addParameter("security", securityType)
      policies.forEachIndexed { i, policy -> mount.addStatement("let policy%L = try security.bind(%L)", i, policy) }
    }
    val routes = TypeSpec.enumBuilder(name).addModifiers(PUBLIC).addDoc("Hummingbird routes for the service.\n")
    val operationNames = NameAllocator()
    val nestedNames = NameAllocator()
    localTypes.forEach { nestedNames.newName(it.name) }
    service.operations.forEachIndexed { index, operation ->
      val op = operation.httpSubscription()
      val nameForOperation = operationNames.newName(op.id.swiftIdentifierName, op)
      val responses =
        SwiftHummingbirdResponses(op, this.index, swiftType, validation, eventVariants, sseMode) { suffix ->
          name.nestedType(nestedNames.newName(nameForOperation.swiftTypeName + suffix))
        }
      responses.eventDeclaration()?.let(routes::addType)
      responses.declaration()?.let(routes::addType)
      val authorization =
        requirements[operation]?.let { requirement ->
          CodeBlock.of(
            "return try await policy%L.withIdentity(for: request, context: context) {",
            policies.indexOf(requirement),
          )
        }
      val resolved = op.policy?.resolve(generationContext) { base, override -> base.merge(override) }
      val limiter =
        resolved?.rateLimit?.value?.let { rate ->
          rateLimitedServices.add(name)
          val variable = "rateLimit$index"
          mount.addStatement("let %N = %L", variable, op.rateLimitSettings(rate))
          variable
        }
      val breaker =
        resolved?.circuitBreaker?.value?.let { policy ->
          breakerServices.add(name)
          val variable = "circuitBreaker$index"
          mount.addStatement("let %N = %L", variable, op.breakerSettings(policy))
          variable
        }
      addOperation(op, nameForOperation, delegate, mount, responses, authorization, resolved, limiter, breaker)
    }
    if (name in rateLimitedServices) mount.addParameter(rateStoreParameter)
    if (name in breakerServices) mount.addParameter(breakerStoreParameter)
    routes.addFunction(mount.build())
    localTypes.forEach(routes::addType)
    for ((type, builder) in listOf(name to routes, delegateName to delegate)) {
      registry.outputOwnership.bind(type, service.outputOrigin(api))
      registry.addServiceType(type, builder, group)
    }
  }

  fun generateAggregate(
    name: DeclaredTypeName,
    services: List<Pair<String, DeclaredTypeName>>,
  ) {
    val context = typeVariable("Context", bound(DeclaredTypeName("Hummingbird", "RequestContext")))
    val register =
      FunctionSpec
        .builder("register")
        .addModifiers(PUBLIC, STATIC)
        .addDoc("Registers the application's service delegates on one router.\n")
        .addTypeVariable(context)
        .addParameter("on", "router", DeclaredTypeName("Hummingbird", "Router").parameterizedBy(context))
    val names = NameAllocator()
    names.newName("router")
    val policies = services.flatMap { servicePolicies.getValue(it.second) }.distinct()
    if (policies.isNotEmpty()) {
      names.newName("security")
      policies.forEach { register.addStatement("_ = try security.bind(%L)", it) }
    }
    val usesRateLimits = services.any { it.second in rateLimitedServices }
    val usesBreakers = services.any { it.second in breakerServices }
    if (usesBreakers) names.newName("circuitBreakerStore")
    if (usesRateLimits) names.newName("rateLimitStore")
    services.forEachIndexed { index, (property, service) ->
      val argument = names.newName(property, service)
      val handler =
        typeVariable("Handler$index", bound(DeclaredTypeName(service.moduleName, "${service.simpleName}Delegate")))
      register.addTypeVariable(handler).addParameter(argument, handler)
      val store =
        buildString {
          if (service in rateLimitedServices) append(", rateLimitStore: rateLimitStore")
          if (service in breakerServices) append(", circuitBreakerStore: circuitBreakerStore")
        }
      if (servicePolicies.getValue(service).isEmpty()) {
        register.addStatement("%T.register(on: router, delegate: %N%L)", service, argument, store)
      } else {
        register.addStatement(
          "try %T.register(on: router, delegate: %N, security: security%L)",
          service,
          argument,
          store,
        )
      }
    }
    if (policies.isNotEmpty()) register.throws(true).addParameter("security", securityType)
    if (usesRateLimits) register.addParameter(rateStoreParameter)
    if (usesBreakers) register.addParameter(breakerStoreParameter)
    registry.addServiceType(
      name,
      TypeSpec
        .enumBuilder(name)
        .addModifiers(PUBLIC)
        .addDoc("Route registration for all services.\n")
        .addFunction(register.build()),
    )
  }

  // AsyncAPI declares the message representation. The HTTP SSE handshake supplies its method and status.
  private fun GeneratedOperation.httpSubscription(): GeneratedOperation {
    if (method != "SUBSCRIBE" || streaming?.kind != GeneratedStreaming.Kind.EVENT_STREAM) return this
    val binding =
      protocol?.bindings.orEmpty().firstOrNull {
        it.kind == GeneratedProtocolBinding.Kind.OPERATION && it.protocol.equals("http", ignoreCase = true)
      }
    val httpMethod = binding?.values?.get("method")
    if (httpMethod != null && httpMethod != "GET") unsupported("SSE over HTTP $httpMethod")
    return copy(method = "GET", responses = responses.map { if (it.status == null) it.copy(status = 200) else it })
  }

  private fun addOperation(
    op: GeneratedOperation,
    name: String,
    delegate: TypeSpec.Builder,
    mount: FunctionSpec.Builder,
    responses: SwiftHummingbirdResponses,
    authorization: CodeBlock?,
    resolved: GeneratedPolicyValues?,
    limiter: String?,
    breaker: String?,
  ) {
    val method = op.method.lowercase()
    if (method !in setOf("get", "post", "put", "patch", "delete", "head", "options")) op.unsupported("method $method")
    if (op.queryString != null) op.unsupported("query-string bindings")
    val signature =
      FunctionSpec
        .abstractBuilder(name)
        .async(true)
        .throws(true)
        .addDoc("Handles %L %L.\n", op.method, op.path)
    val bindings = CodeBlock.builder()
    val args = mutableListOf<CodeBlock>()
    val names = NameAllocator()
    op.requestBody?.let { names.newName("body") }
    if (op.parameters.isNotEmpty()) {
      bindings.addStatement("let parameters = %T(request)", readerType)
    }
    op.parameters.forEachIndexed { i, parameter ->
      val argument = names.newName(parameter.name.swiftIdentifierName, parameter)
      val type = swiftType(parameter.type)
      val optional =
        parameter.location != GeneratedParameter.Location.PATH && parameter.isNullableParameter(GenerationMode.Server)
      signature.addParameter(argument, if (optional) type.makeOptional() else type)
      bindings.bindParameter(op, parameter, i, optional)
      validation(parameter.type.copy(nullable = optional), "request")?.let { check ->
        bindings.add("try %T.validate(arg%L, using: %L)\n", readerType, i, check)
      }
      args += CodeBlock.of("%N: arg%L", argument, i)
    }
    val streamingUpload = op.requestBody?.streaming?.enabledFor(GenerationMode.Server) == true
    op.requestBody?.let { body ->
      args += CodeBlock.of("body: body")
      if (streamingUpload) {
        if (!isRawOctetStream(body.type, body.mediaTypes, body.payloads)) {
          op.unsupported("streaming request bodies other than raw application/octet-stream")
        }
        signature.addParameter("body", if (body.required) uploadType else uploadType.makeOptional())
        bindings.addStatement(
          "let body = try await %T.%L(request, context: context, mediaTypes: [%L])",
          uploadType,
          if (body.required) "bind" else "bindOptional",
          body.mediaTypes.map { CodeBlock.of("%S", it) }.joinToCode(", "),
        )
        bindings.addStatement("defer { %L.close() }", if (body.required) "body" else "body?")
        return@let
      }
      val type = swiftType(body.type)
      if (body.payloads.any {
          swiftType(
            it.type,
          ) != type
        }
      ) {
        op.unsupported("request representations with different types")
      }
      val media =
        hummingbirdMedia(body.mediaTypes, type, request = true) ?: op.unsupported("request media ${body.mediaTypes}")
      val form =
        if (body.mediaTypes.any { it.substringBefore(';').trim().equals("application/x-www-form-urlencoded", true) }) {
          CodeBlock.of(", form: %L", index.swiftFormSchema(op, body.type))
        } else {
          CodeBlock.of("")
        }
      val multipart =
        index.swiftMultipartSchema(op, body)?.let { CodeBlock.of(", multipart: %L", it) } ?: CodeBlock.of("")
      signature.addParameter("body", if (body.required) type else type.makeOptional())
      bindings.add(
        "let body = try await %T.%L(%T.self, from: request, context: context, mediaTypes: %L%L%L%L)\n",
        adapter,
        if (body.required) "decode" else "decodeOptional",
        type,
        media,
        if (body.type.isRawBinary) CodeBlock.of(", rawBody: true%L", form) else form,
        multipart,
        validator(body.type, "request"),
      )
    }
    responses.returnType?.let(signature::returns)
    delegate.addFunction(signature.build())
    mount.addCode("router.on(%S, method: .%L) { request, context -> %T in\n%>", op.path, method, responseType)
    if (authorization != null) mount.addCode("%L\n%>", authorization)
    mount.addCode(bindings.build())
    val problems =
      op.responses.filter { it.isProblem }.mapNotNull { response ->
        if (response.type == null || response.status == null || response.mediaTypes.size != 1) {
          op.unsupported("error response ${response.status}")
        }
        val model = index.modelOrNull(response.type)
        if (model == null || !index.isSchemaProblem(model)) op.unsupported("non-concrete Problem response")
        if (response.headers.isEmpty()) swiftType(response.type) to response.status else null
      } +
        op
          .referencedProblems(index)
          .filterNot { problem ->
            op.responses.any {
              it.status == problem.status &&
                it.headers.isNotEmpty() &&
                it.type?.let(swiftType) == problemType(problem)
            }
          }.map { problem ->
            problemType(problem) to (problem.status ?: op.unsupported("Problem without status"))
          }
    if (problems.distinct().groupBy { it.first }.any { (_, entries) -> entries.size > 1 }) {
      op.unsupported("the same Problem type at multiple statuses")
    }
    if (problems.isNotEmpty()) mount.addCode("do {\n%>")
    val call = CodeBlock.of("try await delegate.%N(%L)", name, args.joinToCode(", "))
    val invocation =
      if (streamingUpload) {
        CodeBlock.of(
          "try await %T.withConsumption(of: body) { %L }",
          uploadType,
          call,
        )
      } else {
        call
      }
    mount.addCode(responses.render(op.guardedDelegateCall(invocation, resolved, limiter, breaker, streamingUpload)))
    if (problems.isNotEmpty()) {
      problems.distinct().forEach { (type, status) ->
        mount.addCode("%<} catch let problem as %T {\n%>", type)
        mount.addStatement(
          "return try %T.problem(problem, status: %L, for: request, context: context)",
          adapter,
          SwiftHummingbirdResponses.status(status),
        )
      }
      mount.addCode("%<}\n")
    }
    if (authorization != null) mount.addCode("%<}\n")
    mount.addCode("%<}\n")
  }

  private fun GeneratedOperation.rateLimitSettings(rate: GeneratedPolicyValues.RateLimit): CodeBlock {
    val value = rate.value ?: unsupported("rateLimit without a value")
    if (rate.window == GeneratedPolicyDuration()) unsupported("zero rateLimit window")
    val arguments =
      buildList {
        add(CodeBlock.of("value: %L", value))
        rate.window?.let { add(CodeBlock.of("window: %L", it.swiftDuration())) }
        rate.minSpacing?.let { add(CodeBlock.of("minSpacing: %L", it.swiftDuration())) }
        rate.type?.let { add(CodeBlock.of("type: .%L", it.name.lowercase())) }
      }
    return CodeBlock.of("%T(%L)", rateLimitType, arguments.joinToCode(", "))
  }

  private fun GeneratedOperation.breakerSettings(policy: GeneratedPolicyValues.CircuitBreaker): CodeBlock {
    val settings =
      buildList {
        policy.requestVolumeThreshold?.let { add(CodeBlock.of("requestVolumeThreshold: %L", it)) }
        policy.failureRatio?.let { add(CodeBlock.of("failureRatio: %L", it)) }
        policy.delay?.let { add(CodeBlock.of("delay: %L", it.swiftDuration())) }
        policy.successThreshold?.let { add(CodeBlock.of("successThreshold: %L", it)) }
      }
    val arguments =
      buildList {
        if (settings.isNotEmpty()) add(CodeBlock.of("settings: .init(%L)", settings.joinToCode(", ")))
        policy.failOn?.let { add(CodeBlock.of("failOn: %L", failurePredicate(it, "circuitBreaker"))) }
        policy.skipOn?.let { add(CodeBlock.of("skipOn: %L", failurePredicate(it, "circuitBreaker"))) }
      }
    return CodeBlock.of("%T(%L)", breakerType, arguments.joinToCode(", "))
  }

  private fun GeneratedOperation.guardedDelegateCall(
    call: CodeBlock,
    resolved: GeneratedPolicyValues?,
    limiter: String?,
    breaker: String?,
    streamingUpload: Boolean,
  ): CodeBlock {
    if (resolved == null) return call
    val timed =
      resolved.timeout?.value?.let { timeout ->
        CodeBlock.of(
          "try await %T.run(for: %L, operation: { %L })",
          DeclaredTypeName("SundayHummingbird", "SundayTimeout"),
          timeout.swiftDuration(),
          call,
        )
      } ?: call

    fun guarded(
      variable: String?,
      store: String,
      body: CodeBlock,
    ): CodeBlock =
      variable?.let {
        CodeBlock.of(
          "try await %N.run(for: .init(api: %S, method: %S, path: %S), using: %N, operation: {\n%>%L\n%<})",
          it,
          api.id ?: api.name,
          method.uppercase(),
          path,
          store,
          body,
        )
      } ?: body
    val limited = guarded(limiter, "rateLimitStore", timed)
    val attempt = guarded(breaker, "circuitBreakerStore", limited)
    val retry = resolved.retry?.value ?: return attempt
    val arguments =
      buildList {
        retry.maxRetries?.let { add(CodeBlock.of("maxRetries: %L", it)) }
        retry.delay?.let { add(CodeBlock.of("delay: %L", it.swiftDuration())) }
        retry.maxDuration?.let { add(CodeBlock.of("maxDuration: %L", it.swiftDuration())) }
        retry.jitter?.let { add(CodeBlock.of("jitter: %L", it.swiftDuration())) }
        retry.retryOn?.let { add(CodeBlock.of("retryOn: %L", failurePredicate(it, "retry"))) }
        retry.abortOn?.let { add(CodeBlock.of("abortOn: %L", failurePredicate(it, "retry"))) }
      }
    val settings =
      if (arguments.isEmpty()) CodeBlock.of("()") else CodeBlock.of("(\n%>%L\n%<)", arguments.joinToCode(",\n"))
    val replayGuard =
      when {
        !streamingUpload -> ""
        requestBody?.required == true -> "canRetry: { body.canRetry }, "
        else -> "canRetry: { body?.canRetry ?? true }, "
      }
    return CodeBlock.of(
      "try await %T%L.run(%Loperation: {\n%>%L\n%<})",
      DeclaredTypeName("SundayHummingbird", "SundayRetry"),
      settings,
      replayGuard,
      attempt,
    )
  }

  private fun GeneratedPolicyDuration.swiftDuration(): CodeBlock =
    when {
      nanos == 0 -> CodeBlock.of(".seconds(%L)", seconds)
      seconds == 0L -> CodeBlock.of(".nanoseconds(%L)", nanos)
      else -> CodeBlock.of(".seconds(%L) + .nanoseconds(%L)", seconds, nanos)
    }

  private fun GeneratedOperation.failurePredicate(
    selectors: List<GeneratedExceptionRef>,
    policy: String,
  ): CodeBlock {
    if (selectors.isEmpty()) return CodeBlock.of("{ _ in false }")
    val checks =
      selectors.map { selector ->
        val type =
          when {
            selector.problem != null -> policyProblemType(selector.problem, policy)
            selector.className == "org.eclipse.microprofile.faulttolerance.exceptions.TimeoutException" ->
              DeclaredTypeName("SundayHummingbird", "SundayTimeout").nestedType("Expired")
            selector.className == "io.smallrye.faulttolerance.api.RateLimitException" ->
              rateLimitType.nestedType("Rejected")
            selector.className == "org.eclipse.microprofile.faulttolerance.exceptions.CircuitBreakerOpenException" ->
              breakerType.nestedType("Open")
            selector.className != null -> unsupported("$policy exception selector '${selector.className}'")
            else -> unsupported("HTTP status $policy selectors")
          }
        CodeBlock.of("$0 is %T", type)
      }
    return CodeBlock.of("{ %L }", checks.joinToCode(" || "))
  }

  private fun GeneratedOperation.policyProblemType(
    name: String,
    policy: String,
  ): TypeName {
    val definitions =
      referencedProblems(index).filter { it.name == name || it.sourceName == name }.ifEmpty {
        emittedProblems.filter { it.name == name || it.sourceName == name }
      }
    val schemas =
      responses.mapNotNull { it.type }.distinct().filter { ref ->
        index.modelOrNull(ref)?.let { it.name == name && index.isSchemaProblem(it) } == true
      }
    if (definitions.size + schemas.size != 1) unsupported("missing or ambiguous $policy Problem '$name'")
    val definition = definitions.singleOrNull() ?: return swiftType(schemas.single())
    if (definition.strategy == GeneratedProblem.Strategy.PAYLOAD) unsupported("payload-only $policy Problem '$name'")
    return problemType(definition)
  }

  private fun CodeBlock.Builder.bindParameter(
    op: GeneratedOperation,
    parameter: GeneratedParameter,
    position: Int,
    optional: Boolean,
  ) {
    val argument = "arg$position"
    val constraints = index.swiftParameterValidation(parameter, argument, optional, readerType)
    if (constraints == null || parameter.type.kind != GeneratedTypeRef.Kind.SCALAR || parameter.type.format != "uuid") {
      addStatement("let %L = %L", argument, parameterBinding(op, parameter))
      constraints?.let(::add)
      return
    }

    // Foundation normalizes the spelling of a UUID, so string facets must see the decoded wire text.
    // Check the contract default as a UUID before emitting it as a string fallback.
    parameter.defaultValue?.let { defaultLiteral(it, parameter.type) }
    val wire = parameter.copy(type = parameter.type.copy(format = null))
    val raw = "raw$position"
    addStatement("let %L = %L", raw, parameterBinding(op, wire))
    if (optional) add("let %L = try %L.map { text in\n%>", argument, raw)
    val text = if (optional) "text" else raw
    index.swiftParameterValidation(wire, text, false, readerType)?.let(::add)
    addStatement(
      "guard let %L = %T(uuidString: %L) else { throw %T(.badRequest) }",
      if (optional) "uuid" else argument,
      swiftType(parameter.type).makeNonOptional(),
      text,
      DeclaredTypeName("Hummingbird", "HTTPError"),
    )
    if (optional) add("return uuid\n%<}\n")
  }

  private fun parameterBinding(
    op: GeneratedOperation,
    parameter: GeneratedParameter,
  ): CodeBlock {
    val location = parameter.location
    val path = location == GeneratedParameter.Location.PATH
    val query = location == GeneratedParameter.Location.QUERY
    val form = query || location == GeneratedParameter.Location.COOKIE
    val list = parameter.type.kind == GeneratedTypeRef.Kind.ARRAY
    val element = if (list) parameter.type.arguments.singleOrNull() else parameter.type
    val wire = parameter.serializationName ?: parameter.name
    val method =
      if (path ||
        parameter.required &&
        !parameter.type.nullable &&
        parameter.defaultValue == null
      ) {
        "required"
      } else {
        "optional"
      }
    val style = parameter.encoding?.style
    val delimited = query && list && style in setOf("pipeDelimited", "spaceDelimited")
    if (query &&
      style == "deepObject" &&
      parameter.encoding.explode != false &&
      parameter.defaultValue == null &&
      parameter.validation.isEmpty() &&
      parameter.constantValue == null &&
      parameter.allowedValues == null &&
      parameter.type.kind in setOf(GeneratedTypeRef.Kind.MAP, GeneratedTypeRef.Kind.NAMED)
    ) {
      return CodeBlock.of(
        "try parameters.%LObject(%S, as: %T.self, schema: %L)",
        method,
        wire,
        swiftType(parameter.type),
        index.swiftFormSchema(op, parameter.type),
      )
    }
    val enum = element?.let(index::modelOrNull)?.kind == GeneratedModel.Kind.ENUM
    if ((!path && !form && location != GeneratedParameter.Location.HEADER) ||
      element == null ||
      (
        !enum &&
          (
            element.kind != GeneratedTypeRef.Kind.SCALAR ||
              element.name !in setOf("string", "integer", "boolean", "number")
          )
      ) ||
      element.format !in
      setOf(null, "int8", "int16", "int32", "int64", "float", "double", "uuid", "uri", "uri-reference") ||
      element.nullable &&
      list ||
      parameter.validation.keys.any { it !in swiftParameterFacets } ||
      (
        !delimited &&
          !(path && style in setOf("label", "matrix")) &&
          style !in setOf(null, if (form) "form" else "simple")
      ) ||
      (delimited && parameter.encoding?.explode == true)
    ) {
      op.unsupported("parameter '${parameter.name}'")
    }
    val type = swiftType(element).makeNonOptional()
    val parser =
      when {
        enum -> CodeBlock.of("{ %T.stringValue(%T.self, from: $0) }", readerType, type)
        element.format == "uuid" -> CodeBlock.of("%T.init(uuidString:)", type)
        element.format in setOf("uri", "uri-reference") -> CodeBlock.of("{ %T(string: $0) }", type)
        query && element.name == "boolean" -> CodeBlock.of("%T.queryBool", readerType)
        element.name == "string" -> CodeBlock.of("{ $0 }")
        else -> CodeBlock.of("{ %T($0) }", type)
      }
    val field =
      when {
        !path -> CodeBlock.of(".%L(%S)", location.name.lowercase(), wire)
        style == "matrix" -> CodeBlock.of(".matrix(context.parameters.require(%S), name: %S)", wire, wire)
        style == "label" -> CodeBlock.of(".label(context.parameters.require(%S))", wire)
        else -> CodeBlock.of(".path(context.parameters.require(%S))", wire)
      }
    val collection =
      when {
        parameter.type.collection == GeneratedCollectionKind.SET -> "Set"
        list -> "List"
        else -> ""
      }
    val binding = CodeBlock.builder().add("try parameters.%L%L(%L", method, collection, field)
    if (list) binding.add(", explode: %L", parameter.encoding?.explode ?: (form && !delimited))
    if (delimited) binding.add(", separator: %S", if (style == "pipeDelimited") "|" else " ")
    binding.add(", parse: %L)", parser)
    parameter.defaultValue?.let { binding.add(" ?? %L", defaultLiteral(it, parameter.type)) }
    return binding.build()
  }

  private fun validator(
    type: GeneratedTypeRef,
    direction: String,
  ): CodeBlock = validation(type, direction)?.let { CodeBlock.of(", validate: %L", it) } ?: CodeBlock.of("")

  private fun GeneratedOperation.unsupported(feature: String): Nothing =
    genError("Swift/Hummingbird does not support $feature for '$id' (${declarationUri ?: path})")
}
