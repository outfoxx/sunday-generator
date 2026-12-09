/*
 * Copyright 2026 Outfox, Inc.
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

package io.outfoxx.sunday.generator.python

import io.outfoxx.sunday.generator.genError
import io.outfoxx.sunday.generator.ir.GeneratedApi
import io.outfoxx.sunday.generator.ir.GeneratedModel
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedParameter
import io.outfoxx.sunday.generator.ir.GeneratedPayload
import io.outfoxx.sunday.generator.ir.GeneratedResponse
import io.outfoxx.sunday.generator.ir.GeneratedService
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.emit.GeneratedApiIndex
import io.outfoxx.sunday.generator.ir.emit.GeneratedEndpointAccess
import io.outfoxx.sunday.generator.ir.emit.GeneratedEndpointPolicy
import io.outfoxx.sunday.generator.ir.emit.GeneratedModelProperties
import io.outfoxx.sunday.generator.ir.emit.GeneratedNominalTypes

/** Renders Litestar server stubs, using [api] to resolve named request body aliases. */
class PythonLitestarRenderer(
  private val packageName: String,
  api: GeneratedApi? = null,
) {

  private val declarationImports =
    PythonImportBindings(
      api?.models.orEmpty().map { PythonSymbol(it.pythonModule(packageName), it.name.pythonTypeName) },
    )
  private val apiIndex = api?.let(::GeneratedApiIndex)
  private val modelProperties = GeneratedModelProperties { type -> apiIndex?.modelOrNull(type) }
  private val nominalTypes = GeneratedNominalTypes { type -> apiIndex?.modelOrNull(type) }

  /** Renders a Litestar service protocol and router factory module. */
  fun renderService(
    service: GeneratedService,
    authentication: Map<String, GeneratedEndpointAccess> = emptyMap(),
    securityPolicies: Map<String, GeneratedEndpointPolicy?>? = null,
  ): PythonModule {
    val location = service.pythonModule(packageName, server = true)
    val module =
      PythonModuleBuilder(location + ".py", packageName.takeUnless { location.substringBeforeLast('.') == it })
    val serviceName = "${service.pythonServiceBaseName.pythonTypeName}Service"
    val routerFactoryName = service.pythonServiceRouterFactoryName

    service.operations.forEach { operation ->
      operation.requestBody?.let { body ->
        val binaryTypes = body.bodyTypes().flatMap { it.bodyAlternatives() }.map { type -> type.isBinaryBody() }
        if (true in binaryTypes && false in binaryTypes) {
          genError("Python/Litestar operation '${operation.id}' mixes binary and structured request bodies")
        }
      }
      operation.renderResponseHeadersType()?.let { headersType ->
        module.addExport(operation.responseHeadersTypeName())
        module.addCode(headersType)
      }
    }
    if (service.operations.any { operation -> operation.parameters.isNotEmpty() }) {
      module.addCode(
        PythonCodeBlock.of(
          """
          def _decode_request_parameter[T](adapter: %T[T], value: object) -> T:
              try:
                  return adapter.validate_python(value, context={"mode": "request"})
              except %T as error:
                  raise %T(
                      detail="Request parameter is invalid",
                      extra=error.errors(include_input=False, include_context=False),
                  ) from error
          """.trimIndent(),
          PythonSymbol("pydantic", "TypeAdapter"),
          PythonSymbol("pydantic", "ValidationError"),
          PythonSymbol("litestar.exceptions", "ValidationException"),
        ),
      )
      service.operations.forEach { operation ->
        operation.parameters.forEach { parameter ->
          val type = parameter.renderParameterType(optional = !parameter.required)
          val adapterName = operation.nominalAdapterName(parameter)
          module.addCode(
            PythonCodeBlock.of(
              "%L: %T[%C] = %C",
              adapterName,
              PythonSymbol("pydantic", "TypeAdapter"),
              type,
              parameter.renderParameterAdapter(),
            ),
          )
          if (parameter.defaultValue != null) {
            module.addCode(
              PythonCodeBlock.of(
                "%L = %L.validate_python(%C)",
                operation.nominalDefaultName(parameter),
                adapterName,
                parameter.renderDefaultValue(),
              ),
            )
          }
        }
      }
    }
    module.addExport(serviceName)
    module.addExport(routerFactoryName)
    module.addCode(service.renderServiceProtocol(serviceName))
    if (securityPolicies == null && GeneratedEndpointAccess.AUTHENTICATED in authentication.values) {
      module.addCode(renderAuthenticationGuard())
    }
    module.addCode(service.renderRouterFactory(serviceName, routerFactoryName, authentication, securityPolicies))
    if (service.operations.any { operation -> operation.streaming != null }) {
      module.addCode(renderServerSentEventsHelper())
    }

    return module.build()
  }

  private fun renderAuthenticationGuard(): PythonCodeBlock =
    PythonCodeBlock.of(
      """
      def _require_authenticated(connection: %T[%T, %T, %T, %T], _: %T) -> None:
          if connection.scope.get("user") is None:
              raise %T()
      """.trimIndent(),
      PythonSymbol("litestar.connection", "ASGIConnection"),
      PythonSymbol("typing", "Any"),
      PythonSymbol("typing", "Any"),
      PythonSymbol("typing", "Any"),
      PythonSymbol("typing", "Any"),
      PythonSymbol("litestar.handlers", "BaseRouteHandler"),
      PythonSymbol("litestar.exceptions", "NotAuthorizedException"),
    )

  private fun GeneratedOperation.renderResponseHeadersType(): PythonCodeBlock? {
    val headers = successResponses().flatMap { response -> response.headers }.distinctBy { header -> header.wireName() }
    if (headers.isEmpty()) {
      return null
    }
    val entries =
      headers.map { header ->
        PythonCodeBlock.of(
          "%S: %T[%C]",
          header.wireName(),
          PythonSymbol("typing", if (header.required) "Required" else "NotRequired"),
          header.type.renderServerPythonType(nullable = false),
        )
      }
    return PythonCodeBlock.of(
      "%L = %T(%S, {%C}, total=False)",
      responseHeadersTypeName(),
      PythonSymbol("typing", "TypedDict"),
      responseHeadersTypeName(),
      PythonCodeBlock.join(entries, separator = ", "),
    )
  }

  private fun GeneratedOperation.responseHeadersTypeName(): String = "${id.pythonTypeName}ResponseHeaders"

  private fun renderServerSentEventsHelper(): PythonCodeBlock =
    PythonCodeBlock.of(
      """
      _server_sent_events = %T
      """.trimIndent(),
      PythonSymbol("sunday.litestar", "server_sent_events", "_sunday_server_sent_events"),
    )

  private fun GeneratedService.renderServiceProtocol(serviceName: String): PythonCodeBlock {
    val methods = PythonCodeBlock.join(operations.map { operation -> operation.renderProtocolMethod() }, "\n\n")

    return PythonCodeBlock.of(
      """
      class %L(%T):
          ${"\"\"\"Application implementation contract for the %L service.\"\"\""}

      %C
      """.trimIndent(),
      serviceName,
      PythonSymbol("typing", "Protocol"),
      pythonServiceBaseName,
      methods,
    )
  }

  private fun GeneratedService.renderRouterFactory(
    serviceName: String,
    routerFactoryName: String,
    authentication: Map<String, GeneratedEndpointAccess>,
    securityPolicies: Map<String, GeneratedEndpointPolicy?>?,
  ): PythonCodeBlock {
    val handlers =
      PythonCodeBlock.join(
        operations.map { operation ->
          if (securityPolicies != null && !securityPolicies.containsKey(operation.id)) {
            genError("Missing security policy for operation '" + operation.id + "'")
          }
          val policy = securityPolicies?.get(operation.id)
          val access =
            if (securityPolicies == null) {
              authentication[operation.id] ?: GeneratedEndpointAccess.UNSPECIFIED
            } else {
              when {
                policy == null -> GeneratedEndpointAccess.UNSPECIFIED
                policy.requirements.isEmpty() -> GeneratedEndpointAccess.PUBLIC
                else -> GeneratedEndpointAccess.AUTHENTICATED
              }
            }
          operation.renderRouteHandler(
            access,
            policy?.takeIf { it.requirements.isNotEmpty() }?.let { name + "." + operation.id },
            securityPolicies != null,
          )
        },
        "\n\n",
      )

    return PythonCodeBlock.of(
      """
      def %L(service: %L%C) -> %T:
          ${"\"\"\"Create a Litestar router for the %L service.\n\n          Configure Litestar with SundayPlugin() for alias-aware models and RFC problem responses.\n          \"\"\""}

      %C%C

          return %T(
              path="/",
              route_handlers=[
      %C
              ],
          )
      """.trimIndent(),
      routerFactoryName,
      serviceName,
      if (securityPolicies != null) {
        PythonCodeBlock.of(", *, security: %T", PythonSecurityRenderer(packageName).securityType)
      } else {
        PythonCodeBlock.of("")
      },
      PythonSymbol("litestar", "Router"),
      pythonServiceBaseName,
      if (securityPolicies != null) {
        PythonCodeBlock.of("    _sunday_security = security\n\n")
      } else {
        PythonCodeBlock.of("")
      },
      handlers,
      PythonSymbol("litestar", "Router"),
      renderRouteHandlerList(),
    )
  }

  private fun GeneratedService.renderRouteHandlerList(): PythonCodeBlock =
    PythonCodeBlock.join(
      operations.map { operation ->
        PythonCodeBlock.of("            %L,", operation.id.pythonIdentifierName)
      },
    )

  private fun GeneratedOperation.renderProtocolMethod(): PythonCodeBlock =
    if (streaming == null) {
      if (hasServiceParameters()) {
        PythonCodeBlock.of(
          """
          |    async def %L(
          |        self,
          |%C
          |    ) -> %C: ...
          """.trimMargin(),
          id.pythonIdentifierName,
          renderServiceParameterLines(),
          renderServiceReturnType(),
        )
      } else {
        val inline =
          PythonCodeBlock.of(
            "    async def %L(self) -> %C: ...",
            id.pythonIdentifierName,
            renderServiceReturnType(),
          )
        if (inline.render(PythonRenderContext(PythonImportSet())).length <= 120) {
          inline
        } else {
          PythonCodeBlock.of(
            "    async def %L(\n        self,\n    ) -> %C: ...",
            id.pythonIdentifierName,
            renderServiceReturnType(),
          )
        }
      }
    } else {
      if (hasServiceParameters()) {
        PythonCodeBlock.of(
          """
          |    def %L(
          |        self,
          |%C
          |    ) -> %T[%C]: ...
          """.trimMargin(),
          id.pythonIdentifierName,
          renderServiceParameterLines(),
          PythonSymbol("collections.abc", "AsyncIterator"),
          returnType().renderServerPythonType(),
        )
      } else {
        PythonCodeBlock.of(
          "    def %L(self) -> %T[%C]: ...",
          id.pythonIdentifierName,
          PythonSymbol("collections.abc", "AsyncIterator"),
          returnType().renderServerPythonType(),
        )
      }
    }

  private fun GeneratedOperation.renderRouteHandler(
    access: GeneratedEndpointAccess,
    policyKey: String?,
    strictSecurity: Boolean,
  ): PythonCodeBlock =
    if (streaming == null) {
      if (hasHandlerParameters()) {
        PythonCodeBlock.of(
          """
          |    %C
          |    async def %L(
          |%C
          |    ) -> %C:
          |        result = await service.%L(%C)
          |        if isinstance(result, %T):
          |%C
          |%C
          """.trimMargin(),
          renderRouteDecorator(access, policyKey, strictSecurity),
          id.pythonIdentifierName,
          renderHandlerParameters(),
          renderRouteReturnType(),
          id.pythonIdentifierName,
          renderServiceArguments(),
          PythonSymbol("sunday.litestar", "ServerResponse", "_SundayServerResponse"),
          renderServerResponseReturn(),
          renderBareServerResult(),
        )
      } else {
        PythonCodeBlock.of(
          """
          |    %C
          |    async def %L() -> %C:
          |        result = await service.%L()
          |        if isinstance(result, %T):
          |%C
          |%C
          """.trimMargin(),
          renderRouteDecorator(access, policyKey, strictSecurity),
          id.pythonIdentifierName,
          renderRouteReturnType(),
          id.pythonIdentifierName,
          PythonSymbol("sunday.litestar", "ServerResponse", "_SundayServerResponse"),
          renderServerResponseReturn(),
          renderBareServerResult(),
        )
      }
    } else {
      if (hasHandlerParameters()) {
        PythonCodeBlock.of(
          """
          |    %C
          |    async def %L(
          |%C
          |    ) -> %T:
          |        events = service.%L(%C)
          |        return %T(_server_sent_events(events))
          """.trimMargin(),
          renderRouteDecorator(access, policyKey, strictSecurity),
          id.pythonIdentifierName,
          renderHandlerParameters(),
          PythonSymbol("litestar.response", "ServerSentEvent"),
          id.pythonIdentifierName,
          renderServiceArguments(),
          PythonSymbol("litestar.response", "ServerSentEvent"),
        )
      } else {
        PythonCodeBlock.of(
          """
          |    %C
          |    async def %L() -> %T:
          |        return %T(_server_sent_events(service.%L()))
          """.trimMargin(),
          renderRouteDecorator(access, policyKey, strictSecurity),
          id.pythonIdentifierName,
          PythonSymbol("litestar.response", "ServerSentEvent"),
          PythonSymbol("litestar.response", "ServerSentEvent"),
          id.pythonIdentifierName,
        )
      }
    }

  private fun GeneratedOperation.hasServiceParameters(): Boolean =
    routeParameters().isNotEmpty() ||
      requestBody != null ||
      queryString != null ||
      queryParameters().isNotEmpty() ||
      headerParameters().isNotEmpty() ||
      cookieParameters().isNotEmpty()

  private fun GeneratedOperation.hasHandlerParameters(): Boolean = hasServiceParameters()

  private fun GeneratedOperation.renderServiceParameterLines(): PythonCodeBlock =
    PythonCodeBlock.join(
      requiredServiceParameters() + optionalServiceParameters(),
      separator = "\n",
    )

  private fun GeneratedOperation.renderHandlerParameters(): PythonCodeBlock =
    PythonCodeBlock.join(
      routeParameters().map { parameter -> parameter.renderPathHandlerParameter() } +
        listOfNotNull(
          requestBody?.takeUnless { body -> body.requiresRequestBody() }?.renderBodyHandlerParameter(),
        ) +
        listOfNotNull(
          (queryString != null || requestBody?.requiresRequestBody() == true).takeIf { it }?.let {
            PythonCodeBlock.of(
              "        request: %T[%T, %T, %T],",
              PythonSymbol("litestar", "Request"),
              PythonSymbol("typing", "Any"),
              PythonSymbol("typing", "Any"),
              PythonSymbol("typing", "Any"),
            )
          },
        ) +
        (queryParameters() + headerParameters() + cookieParameters())
          .filter { parameter -> parameter.required && parameter.defaultValue == null }
          .map { parameter -> parameter.renderHandlerParameter(this) } +
        (queryParameters() + headerParameters() + cookieParameters())
          .filterNot { parameter -> parameter.required && parameter.defaultValue == null }
          .map { parameter -> parameter.renderHandlerParameter(this) },
      separator = "\n",
    )

  private fun GeneratedOperation.renderServiceArguments(): PythonCodeBlock {
    val arguments =
      routeParameters().map { parameter -> renderParameterArgument(parameter) } +
        listOfNotNull(
          requestBody?.let { body ->
            if (body.isBinaryBody()) {
              PythonCodeBlock.of(
                "await %T(request, [%C])",
                PythonSymbol("sunday.litestar", "request_bytes", "_read_body"),
                PythonCodeBlock.join(
                  (body.mediaTypes + body.payloads.flatMap { it.mediaTypes })
                    .distinct()
                    .map { PythonCodeBlock.of("%S", it) },
                  separator = ", ",
                ),
              )
            } else if (body.requiresRuntimeDecode()) {
              PythonCodeBlock.of(
                "await %T(%C, request, %S)",
                PythonSymbol("sunday.litestar", "request_model", "_decode_body"),
                body.renderServerBodyType(),
                body.mediaTypes.first(),
              )
            } else {
              PythonCodeBlock.of("data")
            }
          },
        ) +
        listOfNotNull(
          queryString?.let { type ->
            PythonCodeBlock.of(
              "%T(%C, request)",
              PythonSymbol("sunday.litestar", "query_model", "_sunday_query_model"),
              type.renderServerPythonType(nullable = false),
            )
          },
        ) +
        (queryParameters() + headerParameters() + cookieParameters())
          .filter { parameter -> parameter.required }
          .map { parameter -> renderParameterArgument(parameter) } +
        (queryParameters() + headerParameters() + cookieParameters())
          .filterNot { parameter -> parameter.required }
          .map { parameter -> renderParameterArgument(parameter) }

    return if (parameters.isNotEmpty()) {
      PythonCodeBlock.of(
        "\n%C,\n        ",
        PythonCodeBlock.join(
          arguments.map {
            PythonCodeBlock.of("            %C", it)
          },
          ",\n",
        ),
      )
    } else {
      PythonCodeBlock.join(arguments, separator = ", ")
    }
  }

  private fun GeneratedOperation.requiredServiceParameters(): List<PythonCodeBlock> =
    routeParameters().map { parameter ->
      PythonCodeBlock.of(
        "        %L: %C,",
        parameter.name.pythonIdentifierName,
        parameter.type.renderServerPythonType(nullable = false),
      )
    } +
      listOfNotNull(requestBody?.renderServiceBodyParameter()) +
      listOfNotNull(
        queryString?.let { type ->
          PythonCodeBlock.of("        query_string: %C,", type.renderServerPythonType(nullable = false))
        },
      ) +
      (queryParameters() + headerParameters() + cookieParameters())
        .filter { parameter -> parameter.required }
        .map { parameter -> parameter.renderRequiredServiceParameter() }

  private fun GeneratedOperation.optionalServiceParameters(): List<PythonCodeBlock> =
    (queryParameters() + headerParameters() + cookieParameters())
      .filterNot { parameter ->
        parameter.required
      }.map { parameter ->
        PythonCodeBlock.of(
          "        %L: %C = %C,",
          parameter.name.pythonIdentifierName,
          parameter.renderParameterType(optional = true),
          if (parameter.hasTypedDefault()) {
            PythonCodeBlock.of("%L", nominalDefaultName(parameter))
          } else {
            parameter.renderDefaultValue()
          },
        )
      }

  private fun GeneratedParameter.renderRequiredServiceParameter(): PythonCodeBlock =
    PythonCodeBlock.of(
      "        %L: %C,",
      name.pythonIdentifierName,
      renderParameterType(),
    )

  private fun GeneratedPayload.renderServiceBodyParameter(): PythonCodeBlock =
    PythonCodeBlock.of("        body: %C,", renderServerBodyType())

  private fun GeneratedPayload.renderBodyHandlerParameter(): PythonCodeBlock =
    PythonCodeBlock.of(
      "        data: %T[%C, %T(media_type=%S)],",
      PythonSymbol("typing", "Annotated"),
      renderServerBodyType(),
      PythonSymbol("litestar.params", "Body"),
      mediaTypes.firstOrNull() ?: "application/json",
    )

  private fun GeneratedPayload.renderServerBodyType(): PythonCodeBlock =
    PythonCodeBlock.join(
      bodyTypes()
        .distinct()
        .map { bodyType -> bodyType.renderServerPythonType(nullable = false) },
      separator = " | ",
    )

  private fun GeneratedPayload.bodyTypes(): List<GeneratedTypeRef> =
    payloads.map { payload -> payload.type }.ifEmpty { listOf(type) }

  private fun GeneratedTypeRef.isBinaryBody(): Boolean {
    val declaration = modelProperties.declarationType(this)
    return declaration.kind == GeneratedTypeRef.Kind.SCALAR &&
      (declaration.name in setOf("file", "binary") || declaration.format.equals("binary", ignoreCase = true))
  }

  private fun GeneratedTypeRef.bodyAlternatives(visited: Set<GeneratedTypeRef> = emptySet()): List<GeneratedTypeRef> {
    if (this in visited) return listOf(this)
    val declaration = modelProperties.declarationType(this)
    val model = modelProperties.declarationModel(declaration)
    val alternatives =
      when {
        declaration.kind == GeneratedTypeRef.Kind.UNION -> declaration.arguments
        model?.kind == GeneratedModel.Kind.UNION -> model.aliases
        else -> emptyList()
      }
    return alternatives.flatMap { it.bodyAlternatives(visited + this) }.ifEmpty { listOf(declaration) }
  }

  private fun GeneratedPayload.isBinaryBody(): Boolean =
    bodyTypes().flatMap { type -> type.bodyAlternatives() }.all { type -> type.isBinaryBody() }

  private fun GeneratedPayload.requiresRequestBody(): Boolean = isBinaryBody() || requiresRuntimeDecode()

  private fun GeneratedPayload.requiresRuntimeDecode(): Boolean =
    mediaTypes.firstOrNull()?.let { mediaType ->
      mediaType.endsWith("+xml", ignoreCase = true) ||
        mediaType.endsWith("+yaml", ignoreCase = true) ||
        mediaType.equals("application/xml", ignoreCase = true) ||
        mediaType.equals("text/xml", ignoreCase = true) ||
        mediaType.equals("application/yaml", ignoreCase = true) ||
        mediaType.equals("text/yaml", ignoreCase = true)
    } == true

  private fun GeneratedParameter.renderParameterAdapter(): PythonCodeBlock {
    val adapter = PythonSymbol("pydantic", "TypeAdapter")
    if (!validatesFormattedString()) {
      return PythonCodeBlock.of("%T(%C)", adapter, renderParameterType(optional = !required, validate = true))
    }

    val wire = modelProperties.renderValidatedType(PythonCodeBlock.of("str"), validation, "parameter '$name'", type)
    return PythonCodeBlock.of(
      """
      %T(
          %T[
              %C,
              %T(
                  %T(
                      %C,
                  ).validate_python,
              ),
          ]%L,
      )
      """.trimIndent(),
      adapter,
      PythonSymbol("typing", "Annotated"),
      type.renderServerPythonType(nullable = false),
      PythonSymbol("pydantic", "BeforeValidator"),
      adapter,
      wire,
      if (!required || type.nullable) "\n    | None" else "",
    )
  }

  private fun GeneratedParameter.validatesFormattedString(): Boolean =
    type.kind == GeneratedTypeRef.Kind.SCALAR &&
      (type.name != "string" || !type.format.isNullOrBlank()) &&
      validation.keys.any { it in setOf("minLength", "maxLength", "pattern") }

  private fun GeneratedParameter.handlerWireType(): GeneratedTypeRef? {
    // Litestar must preserve the original spelling until string constraints have been checked.
    if (validatesFormattedString()) return GeneratedTypeRef.scalar("string", nullable = type.nullable)
    val model = apiIndex?.modelOrNull(type) ?: return null
    return when {
      model.nominal -> nominalTypes.scalar(model).type
      nominalTypes.branches(model).isNotEmpty() -> nominalTypes.unionType(model)
      else -> null
    }
  }

  private fun GeneratedOperation.nominalAdapterName(parameter: GeneratedParameter): String =
    "_${id.pythonIdentifierName}_${parameter.name.pythonIdentifierName}_adapter"

  private fun GeneratedOperation.nominalDefaultName(parameter: GeneratedParameter): String =
    "_${id.pythonIdentifierName}_${parameter.name.pythonIdentifierName}_default"

  private fun GeneratedOperation.renderParameterArgument(parameter: GeneratedParameter): PythonCodeBlock {
    val value =
      if (parameter.hasCollectionDefault()) {
        // Litestar's msgspec signature model rejects non-empty mutable defaults. Build a fresh
        // value for an absent collection at the adapter boundary before Pydantic validates it.
        PythonCodeBlock.of(
          "%C if %L is None else %L",
          parameter.renderDefaultValue(),
          parameter.name.pythonIdentifierName,
          parameter.name.pythonIdentifierName,
        )
      } else {
        PythonCodeBlock.of("%L", parameter.name.pythonIdentifierName)
      }
    return PythonCodeBlock.of("_decode_request_parameter(%L, %C)", nominalAdapterName(parameter), value)
  }

  private fun GeneratedParameter.hasCollectionDefault(): Boolean = defaultValue is List<*> || defaultValue is Map<*, *>

  private fun GeneratedParameter.renderPathHandlerParameter(): PythonCodeBlock =
    PythonCodeBlock.of(
      "        %L: %T[%C],",
      name.pythonIdentifierName,
      PythonSymbol("litestar.params", "FromPath"),
      (handlerWireType() ?: type).renderServerPythonType(nullable = false),
    )

  private fun GeneratedParameter.renderHandlerParameter(operation: GeneratedOperation): PythonCodeBlock {
    val marker =
      when (location) {
        GeneratedParameter.Location.QUERY -> PythonSymbol("litestar.params", "QueryParameter")
        GeneratedParameter.Location.HEADER -> PythonSymbol("litestar.params", "HeaderParameter")
        GeneratedParameter.Location.COOKIE -> PythonSymbol("litestar.params", "CookieParameter")
        else -> error("Only query, header, and cookie parameters use annotated handler parameters")
      }
    val type =
      copy(
        type = handlerWireType() ?: type,
      ).renderParameterType(optional = !required || hasCollectionDefault())
    val defaultValue =
      if (hasCollectionDefault()) {
        PythonCodeBlock.of(" = None")
      } else if (required && this.defaultValue == null) {
        PythonCodeBlock.of(
          "",
        )
      } else if (hasTypedDefault() && handlerWireType() == null) {
        PythonCodeBlock.of(" = %L", operation.nominalDefaultName(this))
      } else {
        PythonCodeBlock.of(" = %C", renderDefaultValue())
      }
    val inline =
      PythonCodeBlock.of(
        "        %L: %T[%C, %T(name=%S)]%C,",
        name.pythonIdentifierName,
        PythonSymbol("typing", "Annotated"),
        type,
        marker,
        wireName(),
        defaultValue,
      )
    return if (inline.render(PythonRenderContext(PythonImportSet())).length <= 120) {
      inline
    } else {
      PythonCodeBlock.of(
        "        %L: %T[\n            %C, %T(name=%S)\n        ]%C,",
        name.pythonIdentifierName,
        PythonSymbol("typing", "Annotated"),
        type,
        marker,
        wireName(),
        defaultValue,
      )
    }
  }

  private fun GeneratedOperation.routeParameters(): List<GeneratedParameter> =
    parameters.filter { parameter -> parameter.location == GeneratedParameter.Location.PATH }

  private fun GeneratedOperation.queryParameters(): List<GeneratedParameter> =
    parameters.filter { parameter -> parameter.location == GeneratedParameter.Location.QUERY }

  private fun GeneratedOperation.headerParameters(): List<GeneratedParameter> =
    parameters.filter { parameter -> parameter.location == GeneratedParameter.Location.HEADER }

  private fun GeneratedOperation.cookieParameters(): List<GeneratedParameter> =
    parameters.filter { parameter -> parameter.location == GeneratedParameter.Location.COOKIE }

  private fun GeneratedOperation.returnType(): GeneratedTypeRef =
    successResponse()?.type ?: GeneratedTypeRef.scalar("nil")

  private fun GeneratedOperation.renderSuccessBodyType(): PythonCodeBlock {
    val types =
      successResponses()
        .flatMap { response ->
          response.payloads.map { payload -> payload.type }.ifEmpty { listOfNotNull(response.type) }
        }.filterNot { type -> type.isNil() }
        .distinct()
    return if (types.isEmpty()) {
      PythonCodeBlock.of("None")
    } else {
      PythonCodeBlock.join(types.map { type -> type.renderServerPythonType() }, separator = " | ")
    }
  }

  private fun GeneratedOperation.renderServiceReturnType(): PythonCodeBlock {
    val bodyType = renderSuccessBodyType()
    val headersType =
      if (successResponses().any { response -> response.headers.isNotEmpty() }) {
        PythonCodeBlock.of("%L", responseHeadersTypeName())
      } else {
        PythonCodeBlock.of("dict[str, object]")
      }
    return PythonCodeBlock.of(
      "%C | %T[%C, %C]",
      bodyType,
      PythonSymbol("sunday.litestar", "ServerResponse", "_SundayServerResponse"),
      bodyType,
      headersType,
    )
  }

  private fun GeneratedOperation.renderRouteReturnType(): PythonCodeBlock {
    val bodyType = renderSuccessBodyType()
    if (!hasSuccessBody()) {
      return PythonCodeBlock.of("None")
    }
    return PythonCodeBlock.of(
      "%C | %T[%C]",
      bodyType,
      PythonSymbol("litestar.response", "Response"),
      bodyType,
    )
  }

  private fun GeneratedOperation.renderBareServerResult(): PythonCodeBlock =
    if (!hasSuccessBody()) {
      PythonCodeBlock.of("        return None")
    } else if (successMediaType().isXmlOrYaml()) {
      PythonCodeBlock.of(
        "        return %T(\n" +
          "            %C,\n" +
          "            %T(result, {}, media_type=%S).to_response(default_status=%L),\n" +
          "        )",
        PythonSymbol("typing", "cast"),
        renderRouteReturnType(),
        PythonSymbol("sunday.litestar", "ServerResponse", "_SundayServerResponse"),
        successMediaType(),
        successStatus() ?: 200,
      )
    } else {
      PythonCodeBlock.of("        return result")
    }

  private fun String.isXmlOrYaml(): Boolean =
    endsWith("+xml", ignoreCase = true) ||
      endsWith("+yaml", ignoreCase = true) ||
      equals("application/xml", ignoreCase = true) ||
      equals("text/xml", ignoreCase = true) ||
      equals("application/yaml", ignoreCase = true) ||
      equals("text/yaml", ignoreCase = true)

  private fun GeneratedOperation.renderServerResponseReturn(): PythonCodeBlock =
    PythonCodeBlock.of(
      "            return %T(\n" +
        "                %C,\n" +
        "                result.to_response(default_status=%L, default_media_type=%S),\n" +
        "            )",
      PythonSymbol("typing", "cast"),
      renderRouteReturnType(),
      successStatus() ?: 200,
      successMediaType(),
    )

  private fun GeneratedOperation.hasSuccessBody(): Boolean =
    successResponses().any { response ->
      response.payloads.any { payload -> !payload.type.isNil() } || response.type?.isNil() == false
    }

  private fun GeneratedOperation.successResponses(): List<GeneratedResponse> =
    responses.filter { response -> response.status == null || response.status in 200..299 }

  private fun GeneratedOperation.successMediaType(): String =
    successResponses().firstNotNullOfOrNull { response ->
      response.payloads.firstNotNullOfOrNull { payload -> payload.mediaTypes.firstOrNull() }
        ?: response.mediaTypes.firstOrNull()
    } ?: "application/json"

  private fun GeneratedOperation.successResponse(): GeneratedResponse? =
    responses.firstOrNull { response -> response.status in 200..299 && response.type != null }
      ?: responses.firstOrNull { response -> streaming != null && response.type != null }

  private fun GeneratedOperation.successStatus(): Int? =
    responses.firstOrNull { response -> response.status in 200..299 }?.status

  private fun GeneratedTypeRef.isNil(): Boolean = kind == GeneratedTypeRef.Kind.SCALAR && name == "nil"

  private fun GeneratedOperation.litestarPath(): String {
    var result = path
    routeParameters().forEach { parameter ->
      val pathType = if (parameter.validatesFormattedString()) "str" else parameter.type.litestarPathType()
      result =
        result.replace(
          "{${parameter.wireName()}}",
          "{${parameter.name.pythonIdentifierName}:$pathType}",
        )
    }
    return result
  }

  private fun GeneratedParameter.wireName(): String = serializationName ?: name

  private fun GeneratedParameter.renderParameterType(
    optional: Boolean = false,
    validate: Boolean = false,
  ): PythonCodeBlock {
    val constantContentType =
      (constantValue as? String)?.takeIf {
        location == GeneratedParameter.Location.HEADER && wireName().equals("Content-Type", ignoreCase = true)
      }
    val valueType = constantContentType?.renderPythonLiteralType() ?: type.renderServerPythonType(nullable = false)
    val constrained =
      if (validate && type.kind == GeneratedTypeRef.Kind.SCALAR) {
        modelProperties.renderValidatedType(valueType, validation, "parameter '$name'", type)
      } else {
        valueType
      }
    return if (optional || type.nullable) PythonCodeBlock.of("%C | None", constrained) else constrained
  }

  private fun GeneratedParameter.renderDefaultValue(): PythonCodeBlock =
    defaultValue?.pythonValueCode() ?: PythonCodeBlock.of("None")

  private fun GeneratedOperation.renderRouteDecorator(
    access: GeneratedEndpointAccess,
    policyKey: String?,
    strictSecurity: Boolean,
  ): PythonCodeBlock {
    val methodName =
      when (method.uppercase()) {
        "PUBLISH" -> "POST"
        "SUBSCRIBE" -> "GET"
        else -> method.uppercase()
      }
    val arguments =
      buildList {
        add(PythonCodeBlock.of("%S", litestarPath()))
        if (methodName == "OPTIONS") {
          add(PythonCodeBlock.of("http_method=%S", methodName))
        }
        successStatus()?.let { status -> add(PythonCodeBlock.of("status_code=%L", status)) }
        val mediaType = successMediaType()
        if (streaming == null && hasSuccessBody() && mediaType.substringBefore(';').trim().equals("text/plain", true)) {
          add(PythonCodeBlock.of("media_type=%S", mediaType))
        }
        when (access) {
          GeneratedEndpointAccess.AUTHENTICATED -> {
            if (strictSecurity) {
              val key = policyKey ?: genError("Missing security policy for operation '$id'")
              add(PythonCodeBlock.of("guards=[_sunday_security.guard(%S)]", key))
            } else {
              add(PythonCodeBlock.of("guards=[_require_authenticated]"))
            }
          }
          GeneratedEndpointAccess.PUBLIC -> add(PythonCodeBlock.of("opt={\"exclude_from_auth\": True}"))
          GeneratedEndpointAccess.UNSPECIFIED -> Unit
        }
      }
    if (strictSecurity) {
      return PythonCodeBlock.of(
        "@%T(\n%C\n    )",
        methodName.routeDecorator(),
        PythonCodeBlock.join(arguments.map { PythonCodeBlock.of("        %C,", it) }, "\n"),
      )
    }
    return PythonCodeBlock.of(
      "@%T(%C)",
      methodName.routeDecorator(),
      PythonCodeBlock.join(arguments, separator = ", "),
    )
  }

  private fun String.routeDecorator(): PythonSymbol =
    when (this) {
      "DELETE" -> PythonSymbol("litestar", "delete")
      "HEAD" -> PythonSymbol("litestar", "head")
      "PATCH" -> PythonSymbol("litestar", "patch")
      "POST" -> PythonSymbol("litestar", "post")
      "PUT" -> PythonSymbol("litestar", "put")
      "GET" -> PythonSymbol("litestar", "get")
      "OPTIONS" -> PythonSymbol("litestar", "route")
      else -> PythonSymbol("litestar", "get")
    }

  private fun GeneratedTypeRef.litestarPathType(): String =
    when (kind) {
      GeneratedTypeRef.Kind.SCALAR ->
        when (format?.lowercase()?.ifBlank { null } ?: name.lowercase()) {
          "date" -> "date"
          "date-time", "datetime", "date-time-only", "datetime-only" -> "datetime"
          "number" -> "float"
          "integer" -> "int"
          "time", "time-only" -> "time"
          "uuid" -> "uuid"
          else -> "str"
        }
      else -> "str"
    }

  private fun GeneratedTypeRef.renderServerPythonType(nullable: Boolean = true): PythonCodeBlock {
    val type =
      when (kind) {
        GeneratedTypeRef.Kind.NAMED ->
          PythonCodeBlock.of(
            "%T",
            declarationImports
              .symbol(
                apiIndex?.modelOrNull(this)?.pythonModule(packageName) ?: "$packageName.models",
                name.pythonTypeName,
              ).let { if (it.module == "$packageName.models") it.copy(module = ".models") else it },
          )
        GeneratedTypeRef.Kind.ARRAY ->
          PythonCodeBlock.of(
            "list[%C]",
            arguments.firstOrNull()?.renderServerPythonType(nullable = false) ?: PythonCodeBlock.of("object"),
          )
        GeneratedTypeRef.Kind.MAP ->
          PythonCodeBlock.of(
            "dict[str, %C]",
            arguments.firstOrNull()?.renderServerPythonType(nullable = false) ?: PythonCodeBlock.of("object"),
          )
        GeneratedTypeRef.Kind.UNION ->
          if (arguments.isEmpty()) {
            PythonCodeBlock.of("object")
          } else {
            PythonCodeBlock.join(
              arguments.map { type ->
                type.renderServerPythonType(nullable = false)
              },
              separator = " | ",
            )
          }
        GeneratedTypeRef.Kind.SCALAR -> renderPythonType(nullable = false)
      }

    return if (nullable && this.nullable) {
      PythonCodeBlock.of("%C | None", type)
    } else {
      type
    }
  }
}
