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

import com.squareup.kotlinpoet.NameAllocator
import io.outfoxx.sunday.generator.GenerationMode
import io.outfoxx.sunday.generator.genError
import io.outfoxx.sunday.generator.ir.GeneratedExchange
import io.outfoxx.sunday.generator.ir.GeneratedModel
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedParameter
import io.outfoxx.sunday.generator.ir.GeneratedPayload
import io.outfoxx.sunday.generator.ir.GeneratedResponse
import io.outfoxx.sunday.generator.ir.GeneratedSecurityBinding
import io.outfoxx.sunday.generator.ir.GeneratedService
import io.outfoxx.sunday.generator.ir.GeneratedStreaming
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.emit.GeneratedClientSecurity
import io.outfoxx.sunday.generator.ir.emit.GeneratedModelIndex
import io.outfoxx.sunday.generator.ir.emit.GeneratedModelProperties
import io.outfoxx.sunday.generator.ir.emit.GeneratedNominalTypes
import io.outfoxx.sunday.generator.ir.emit.GeneratedProblemIndex
import io.outfoxx.sunday.generator.ir.emit.credentialTransport
import io.outfoxx.sunday.generator.ir.emit.defaultMediaSelection
import io.outfoxx.sunday.generator.ir.emit.enabledFor
import io.outfoxx.sunday.generator.ir.emit.flattenedUnionTypes
import io.outfoxx.sunday.generator.ir.emit.isNullableParameter

/** Renders declarative transport-neutral Sunday Python clients from generated IR. */
class PythonClientRenderer(
  private val packageName: String,
  private val registerProblems: Boolean = false,
  private val problems: List<io.outfoxx.sunday.generator.ir.GeneratedProblem> = emptyList(),
  private val models: List<GeneratedModel> = emptyList(),
  private val defaultMediaTypes: List<String> = listOf("application/json"),
  private val profile: String? = null,
  private val configurationFactories: Boolean = false,
  private val security: (GeneratedService, GeneratedOperation) -> GeneratedClientSecurity? = { _, _ -> null },
) {

  private val modelIndex = GeneratedModelIndex(models)
  private val problemIndex = GeneratedProblemIndex(problems)
  private val declarationImports =
    PythonImportBindings(
      models.map { PythonSymbol(it.pythonModule(packageName), it.name.pythonTypeName) } +
        problems.map { PythonSymbol(it.pythonModule(packageName), it.name.pythonTypeName) },
    )

  private fun model(reference: GeneratedTypeRef): GeneratedModel? = modelIndex.modelOrNull(reference)

  private val nominalTypes = GeneratedNominalTypes(::model)
  private val modelProperties = GeneratedModelProperties(::model)

  private var adapterNames = emptyMap<Pair<String, String>, String>()

  /** Renders one generated service client. */
  fun renderService(service: GeneratedService): PythonModule {
    val location = service.pythonModule(packageName)
    val module =
      PythonModuleBuilder(location + ".py", packageName.takeUnless { location.substringBeforeLast('.') == it })
    val className = "${service.pythonServiceBaseName.pythonTypeName}Client"
    val mediaSelection = service.defaultMediaSelection(defaultMediaTypes)
    val problemRegistration =
      if (registerProblems) {
        val modules =
          problems
            .map {
              it.pythonModule(
                packageName,
              )
            }.plus(models.filter(PythonProblemModels(models)::isProblem).map { it.pythonProblemModule(packageName) })
            .distinct()
            .ifEmpty { listOf("$packageName.problems") }
        PythonCodeBlock.join(
          modules.mapIndexed { index, owner ->
            val local = owner == "$packageName.problems"
            PythonCodeBlock.of(
              "\n        %T(self.transport)",
              PythonSymbol(
                if (local) ".problems" else owner,
                "register_problems",
                if (modules.size > 1) "register_problems_$index" else null,
              ),
            )
          },
          separator = "",
        )
      } else {
        PythonCodeBlock.of("")
      }

    module.addExport(className)
    val adapterTypes = service.adapterTypes().distinctBy { it.adapterKey() }
    val allocator = NameAllocator()
    adapterNames =
      adapterTypes.associate { type -> type.adapterKey() to allocator.newName(type.adapterNameSuggestion()) }
    adapterTypes.forEach { type -> module.addCode(type.renderAdapterConstant()) }
    service.operations.forEach { operation ->
      operation.parameters.filter { it.hasTypedDefault() }.forEach { parameter ->
        module.addCode(
          PythonCodeBlock.of(
            "%C%C",
            operation.defaultPrefix(parameter),
            parameter.renderDefaultValue(operation.defaultPrefix(parameter)),
          ),
        )
      }
      operation.renderDecoderFunctions()?.let(module::addCode)
      operation.renderResponseSpecConstant()?.let(module::addCode)
    }
    module.addCode(
      PythonCodeBlock.of(
        """
        class %L[TransportRequestT, TransportResponseT]:
            ${"\"\"\"Client operations for the %L service.\"\"\""}

            def __init__(
                self,
                transport: %T[TransportRequestT, TransportResponseT],
                *,
                default_content_types: %T[%T] = %C,
                default_accept_types: %T[%T] = %C,%C
            ) -> None:
                self.transport = transport
                self.default_content_types = tuple(default_content_types)
                self.default_accept_types = tuple(default_accept_types)%C%C

        %C
        """.trimIndent(),
        className,
        service.pythonServiceBaseName,
        PythonSymbol("sunday", "Transport"),
        PythonSymbol("collections.abc", "Sequence"),
        PythonSymbol("sunday", "MediaType"),
        renderMediaTypes(mediaSelection.contentTypes),
        PythonSymbol("collections.abc", "Sequence"),
        PythonSymbol("sunday", "MediaType"),
        renderMediaTypes(mediaSelection.acceptTypes),
        if (configurationFactories) {
          PythonCodeBlock.of(
            "\n        client_settings: %T | None = None,",
            PythonSymbol("sunday", "ClientSettings"),
          )
        } else {
          PythonCodeBlock.of("")
        },
        if (configurationFactories) {
          PythonCodeBlock.of(
            "\n        self._client_settings = client_settings",
          )
        } else {
          PythonCodeBlock.of("")
        },
        problemRegistration,
        PythonCodeBlock.join(
          buildList {
            if (service.operations.any { it.requestBody?.hasContentTypePreferences() == true }) {
              add(
                PythonCodeBlock.of(
                  "    def _preferred_content_types(self, *declared: %T) -> tuple[%T, ...]:\n" +
                    "        defaults = self.default_content_types\n" +
                    "        return tuple(sorted(declared, key=lambda t: defaults.index(t) if t in defaults else len(defaults)))",
                  PythonSymbol("sunday", "MediaType"),
                  PythonSymbol("sunday", "MediaType"),
                ),
              )
            }
            service.operations.forEach { operation ->
              operation.renderRequestPayloadFunction()?.let(::add)
              val security = security(service, operation)
              add(operation.renderOperationMethod(mediaSelection.contentTypes, mediaSelection.acceptTypes, security))
            }
          },
          separator = "\n\n",
        ),
      ),
    )
    return module.build()
  }

  private fun GeneratedOperation.renderOperationMethod(
    defaultContentTypes: List<String>,
    defaultAcceptTypes: List<String>,
    security: GeneratedClientSecurity?,
  ): PythonCodeBlock {
    val signature = renderSignatureParameters()
    val checkedParameters = validationParameters()
    val parameterValidationName =
      checkedParameters.takeIf { it.isNotEmpty() }?.let {
        val names = NameAllocator(preallocateKeywords = false)
        httpParameters().filter { it.constantValue == null }.forEach { names.newName(it.name.pythonIdentifierName) }
        names.newName("validate_parameters")
      }
    val responseType = renderSuccessType()
    val operationType =
      when {
        streaming?.kind == GeneratedStreaming.Kind.EVENT_SOURCE -> PythonSymbol("sunday", "EventSource")
        streaming?.kind == GeneratedStreaming.Kind.EVENT_STREAM -> PythonSymbol("sunday", "EventStream")
        nullify != null -> PythonSymbol("sunday", "NullableOperation")
        requestBody.isPythonStreamingRequestBody -> PythonSymbol("sunday", "StreamingOperation")
        else -> PythonSymbol("sunday", "Operation")
      }
    val operationReturnType =
      when {
        streaming?.kind == GeneratedStreaming.Kind.EVENT_SOURCE -> PythonCodeBlock.of("%T", operationType)
        streaming?.kind == GeneratedStreaming.Kind.EVENT_STREAM ->
          PythonCodeBlock.of(
            "%T[%C]",
            operationType,
            responseType,
          )
        exchange == GeneratedExchange.REQUEST -> PythonCodeBlock.of("TransportRequestT")
        exchange == GeneratedExchange.RESPONSE -> PythonCodeBlock.of("TransportResponseT")
        else -> PythonCodeBlock.of("%T[%C, TransportRequestT, TransportResponseT]", operationType, responseType)
      }
    val body =
      if (streaming?.kind == GeneratedStreaming.Kind.EVENT_SOURCE) {
        PythonCodeBlock.of(
          "        request_spec: %T[%C] = %C\n" +
            "        return self.transport.event_source(request_spec)",
          PythonSymbol("sunday", "RequestSpec"),
          renderRequestBodyType(),
          renderRequestSpec(defaultContentTypes, defaultAcceptTypes, security, parameterValidationName),
        )
      } else if (streaming?.kind == GeneratedStreaming.Kind.EVENT_STREAM) {
        PythonCodeBlock.of(
          """
          |        request_spec: %T[%C] = %C
          |        return self.transport.event_stream(request_spec, %L)
          """.trimMargin(),
          PythonSymbol("sunday", "RequestSpec"),
          renderRequestBodyType(),
          renderRequestSpec(defaultContentTypes, defaultAcceptTypes, security, parameterValidationName),
          eventDecoderName(),
        )
      } else if (exchange != null) {
        val transportCall =
          when (exchange) {
            GeneratedExchange.REQUEST -> "        return await self.transport.transport_request(request_spec)"
            GeneratedExchange.RESPONSE ->
              "        return await self.transport.execute_request(request_spec)"
          }
        PythonCodeBlock.of(
          "        request_spec: %T[%C] = %C\n%L",
          PythonSymbol("sunday", "RequestSpec"),
          renderRequestBodyType(),
          renderRequestSpec(defaultContentTypes, defaultAcceptTypes, security, parameterValidationName),
          transportCall,
        )
      } else {
        PythonCodeBlock.of(
          """
          |        request_spec: %T[%C] = %C
          |        operation_spec: %T[%C, %C] = %T(
          |            request=request_spec,
          |            responses=%L,
          |        )
          |%C
          """.trimMargin(),
          PythonSymbol("sunday", "RequestSpec"),
          renderRequestBodyType(),
          renderRequestSpec(defaultContentTypes, defaultAcceptTypes, security, parameterValidationName),
          PythonSymbol("sunday", "OperationSpec"),
          renderRequestBodyType(),
          responseType,
          PythonSymbol("sunday", "OperationSpec"),
          responseSpecsName(),
          renderOperationConstruction(operationType),
        )
      }

    val validatedBody =
      if (checkedParameters.isEmpty()) {
        body
      } else {
        PythonCodeBlock.of(
          "\n        def %L() -> None:\n%C\n\n%C",
          requireNotNull(parameterValidationName),
          PythonCodeBlock.join(
            checkedParameters.map { (name, type) ->
              val adapter = type.adapterName()
              val arguments = "$name, strict=True, context={\"mode\": \"request\"}"
              val inline = "                $adapter.validate_python($arguments)"
              val validation =
                if (inline.length <= 120) {
                  inline
                } else {
                  "                $adapter.validate_python(\n                    $arguments\n                )"
                }
              PythonCodeBlock.of("            if %L is not None:\n%L", name, validation)
            },
            separator = "\n",
          ),
          body,
        )
      }
    val functionPrefix = if (exchange != null && streaming == null) "async def" else "def"
    val isolatedBody = PythonCodeBlock.of("%C%C", renderDefaultCopies(), validatedBody)

    return if (!hasSignatureParameters()) {
      PythonCodeBlock.of(
        """
            %L %L(self) -> %C:
                ${"\"\"\"Create the %L operation.\"\"\""}
        %C
        """.trimIndent(),
        functionPrefix,
        id.pythonIdentifierName,
        operationReturnType,
        id,
        isolatedBody,
      )
    } else {
      PythonCodeBlock.of(
        """
            %L %L(
                self,
        %C
            ) -> %C:
                ${"\"\"\"Create the %L operation.\"\"\""}
        %C
        """.trimIndent(),
        functionPrefix,
        id.pythonIdentifierName,
        signature,
        operationReturnType,
        id,
        isolatedBody,
      )
    }
  }

  private fun GeneratedOperation.renderDefaultCopies(): PythonCodeBlock =
    PythonCodeBlock.join(
      httpParameters().filter { it.constantValue == null && it.hasMutableDefault() }.map { parameter ->
        // Copy before capturing parameters so deferred validation and encoding see the same per-call value.
        PythonCodeBlock.of(
          "        if %L is %L:\n            %L = %T(%L)\n",
          parameter.name.pythonIdentifierName,
          defaultName(parameter),
          parameter.name.pythonIdentifierName,
          PythonSymbol("copy", "deepcopy", "_deepcopy"),
          parameter.name.pythonIdentifierName,
        )
      },
      separator = "",
    )

  private fun GeneratedOperation.renderOperationConstruction(operationType: PythonSymbol): PythonCodeBlock =
    nullify?.let { nullify ->
      val problemTypes =
        nullify.problems.mapNotNull { problem ->
          problem.takeIf { type -> type.kind == GeneratedTypeRef.Kind.NAMED }?.let { type ->
            PythonCodeBlock.of(
              "%T",
              declarationImports
                .symbol(
                  problemIndex.problemOrNull(type)?.pythonModule(packageName) ?: "$packageName.problems",
                  type.name.pythonTypeName,
                ).let { if (it.module == "$packageName.problems") it.copy(module = ".problems") else it },
            )
          }
        }
      PythonCodeBlock.of(
        "        return %T(\n" +
          "            self.transport,\n" +
          "            operation_spec,\n" +
          "            %T(statuses=%C, problem_types=%C),\n" +
          "        )",
        operationType,
        PythonSymbol("sunday", "NullifySpec"),
        renderTuple(nullify.statuses.map { status -> PythonCodeBlock.of("%L", status) }),
        renderTuple(problemTypes),
      )
    } ?: PythonCodeBlock.of("        return %T(self.transport, operation_spec)", operationType)

  private fun renderTuple(values: List<PythonCodeBlock>): PythonCodeBlock =
    if (values.isEmpty()) {
      PythonCodeBlock.of("()")
    } else {
      PythonCodeBlock.of("(%C,)", PythonCodeBlock.join(values, separator = ", "))
    }

  private fun GeneratedOperation.renderRequestSpec(
    defaultContentTypes: List<String>,
    defaultAcceptTypes: List<String>,
    security: GeneratedClientSecurity?,
    parameterValidationName: String?,
  ): PythonCodeBlock =
    PythonCodeBlock.of(
      """
      |%T(
      |            method=%S,
      |            path_template=%C,
      |%C%C%C%C%C        )
      """.trimMargin(),
      PythonSymbol("sunday", "RequestSpec"),
      httpMethod(),
      renderPathTemplate(),
      renderTemplateParameterArgument(),
      PythonCodeBlock.of(
        "%C%C",
        renderParameterArgument(),
        if (parameterValidationName != null) {
          PythonCodeBlock.of("            parameter_validation=%L,\n", parameterValidationName)
        } else {
          PythonCodeBlock.of("")
        },
      ),
      renderRequestPayloadSpec(defaultContentTypes),
      renderAcceptTypes(defaultAcceptTypes),
      if (configurationFactories) {
        PythonCodeBlock.of(
          if (security != null ||
            (
              "            security=self._client_settings.bindings.get(${id.pythonStringLiteral()}, ())" +
                " if self._client_settings is not None else (),"
            ).length >
            120
          ) {
            "            security=self._client_settings.bindings.get(%S, ())\n            if self._client_settings is not None\n            else %C,\n"
          } else {
            "            security=self._client_settings.bindings.get(%S, ()) if self._client_settings is not None else %C,\n"
          },
          id,
          security?.renderBindings() ?: PythonCodeBlock.of("()"),
        )
      } else {
        security?.let { PythonCodeBlock.of("            security=%C,\n", it.renderBindings()) }
          ?: PythonCodeBlock.of("")
      },
    )

  private fun GeneratedClientSecurity.renderBindings(): PythonCodeBlock =
    if (bindings.isEmpty()) {
      PythonCodeBlock.of("()")
    } else {
      PythonCodeBlock.of(
        "(\n%C\n            )",
        PythonCodeBlock.join(
          bindings.map { (name, binding) ->
            val transport = schemes.getValue(name).credentialTransport()
            val arguments =
              mutableListOf(
                PythonCodeBlock.of("scheme=%S", name),
                PythonCodeBlock.of("provider=%S", binding.provider),
                PythonCodeBlock.of("flow=%S", (binding.flow ?: GeneratedSecurityBinding.Flow.EXTERNAL).wireName),
                PythonCodeBlock.of(
                  "scopes=%C",
                  renderTuple(
                    requirement.permissions[name].orEmpty().map {
                      PythonCodeBlock.of("%S", it)
                    },
                  ),
                ),
              )
            mapOf(
              "profile" to profile,
              "discovery_url" to binding.discoveryUrl,
              "authorization_url" to binding.authorizationUrl,
              "token_url" to binding.tokenUrl,
              "refresh_url" to binding.refreshUrl,
              "audience" to binding.audience,
              "resource" to binding.resource,
            ).forEach { (key, value) -> value?.let { arguments += PythonCodeBlock.of("%L=%S", key, it) } }
            arguments +=
              PythonCodeBlock.of(
                "transport=%T(\n                        location=%S,\n                        name=%S,\n%C                    )",
                PythonSymbol("sunday", "SecurityTransport"),
                transport.location,
                transport.name,
                transport.prefix?.let { PythonCodeBlock.of("                        prefix=%S,\n", it) }
                  ?: PythonCodeBlock.of(""),
              )
            PythonCodeBlock.of(
              "                %T(\n                    %C,\n                ),",
              PythonSymbol("sunday", "SecurityBinding"),
              PythonCodeBlock.join(arguments, ",\n                    "),
            )
          },
        ),
      )
    }

  private fun GeneratedOperation.renderRequestPayloadSpec(defaultContentTypes: List<String>): PythonCodeBlock =
    when {
      requestBody == null -> PythonCodeBlock.of("")
      requestBody.payloads.isNotEmpty() ->
        PythonCodeBlock.of(
          "            payload=self.%L(body)%L,\n",
          requestPayloadFunctionName(),
          if (requestBody.required) "" else " if body is not None else None",
        )
      else ->
        PythonCodeBlock.of(
          "            body=body,\n" +
            "            content_types=%C,\n" +
            "%C",
          if (requestBody.mediaTypes.size > 1) {
            renderRequestContentTypes(requestBody.mediaTypes, "            ")
          } else if (requestBody.mediaTypes == defaultContentTypes) {
            PythonCodeBlock.of("self.default_content_types")
          } else {
            renderMediaTypes(requestBody.mediaTypes)
          },
          if (requestBody.isPythonStreamingRequestBody ||
            requestBody.requestVariants().any { it.runtimeType() != null }
          ) {
            PythonCodeBlock.of("")
          } else {
            PythonCodeBlock.of(
              "            body_adapter=%L%L,\n",
              requestBody.type.adapterName(),
              if (requestBody.required) "" else " if body is not None else None",
            )
          },
        )
    }

  private fun GeneratedOperation.renderAcceptTypes(defaultAcceptTypes: List<String>): PythonCodeBlock {
    val acceptTypes = responseVariants().flatMap { variant -> variant.mediaTypes }.distinct()
    if (acceptTypes.isEmpty()) {
      return PythonCodeBlock.of("")
    }
    return PythonCodeBlock.of(
      "            accept_types=%C,\n",
      if (acceptTypes == defaultAcceptTypes) {
        PythonCodeBlock.of("self.default_accept_types")
      } else {
        renderMediaTypes(acceptTypes)
      },
    )
  }

  private fun GeneratedOperation.renderParameterArgument(): PythonCodeBlock =
    if (requestParameters().isEmpty() && queryString == null) {
      PythonCodeBlock.of("")
    } else {
      PythonCodeBlock.of("            parameters=%C,\n", renderParameterSpecs())
    }

  private fun GeneratedOperation.renderParameterSpecs(): PythonCodeBlock {
    val parameters = requestParameters()
    if (parameters.isEmpty() && queryString == null) {
      return PythonCodeBlock.of("()")
    }
    if (parameters.size == 1 && queryString == null && parameters.single().usesDefaultEncoding()) {
      val inline = PythonCodeBlock.of("(%C,)", parameters.single().renderInlineParameterSpec())
      val context = PythonRenderContext(PythonImportSet())
      if ("            parameters=,".length + inline.render(context).length <= 120) {
        return inline
      }
    }
    val specs =
      parameters.map { it.renderParameterSpec() } +
        listOfNotNull(
          queryString?.let {
            PythonCodeBlock.of(
              "                %T(name=%S, value=%T(query_string), location=%T.QUERY),",
              PythonSymbol("sunday", "ParameterSpec"),
              "",
              PythonSymbol("sunday", "parameter_object"),
              PythonSymbol("sunday", "ParameterLocation"),
            )
          },
        )
    return PythonCodeBlock.of(
      """
      |(
      |%C
      |            )
      """.trimMargin(),
      PythonCodeBlock.join(specs, separator = "\n"),
    )
  }

  private fun GeneratedParameter.usesDefaultEncoding(): Boolean =
    encoding?.let { encoding ->
      encoding.style == null &&
        encoding.explode == null &&
        encoding.allowReserved != true &&
        encoding.allowEmptyValue != true
    } ?: true

  private fun GeneratedParameter.renderInlineParameterSpec(): PythonCodeBlock {
    val value = constantValue?.pythonValueCode() ?: PythonCodeBlock.of("%L", name.pythonIdentifierName)
    return PythonCodeBlock.of(
      "%T(name=%S, value=%C, location=%T.%L)",
      PythonSymbol("sunday", "ParameterSpec"),
      wireName(),
      value,
      PythonSymbol("sunday", "ParameterLocation"),
      location.name,
    )
  }

  private fun GeneratedParameter.renderParameterSpec(): PythonCodeBlock {
    val value = renderRequestValue()
    val encoding = encoding
    val optionalArguments =
      listOfNotNull(
        encoding?.style?.let { style -> PythonCodeBlock.of("style=%C", style.renderParameterStyle()) },
        encoding?.explode?.let { explode -> PythonCodeBlock.of("explode=%L", explode.pythonBoolean()) },
        encoding?.allowReserved?.takeIf { it }?.let { PythonCodeBlock.of("allow_reserved=True") },
        encoding?.allowEmptyValue?.takeIf { it }?.let { PythonCodeBlock.of("allow_empty_value=True") },
      )
    if (optionalArguments.isEmpty()) {
      return PythonCodeBlock.of(
        "                %T(name=%S, value=%C, location=%T.%L),",
        PythonSymbol("sunday", "ParameterSpec"),
        wireName(),
        value,
        PythonSymbol("sunday", "ParameterLocation"),
        location.name,
      )
    }
    return PythonCodeBlock.of(
      """
      |                %T(
      |                    name=%S,
      |                    value=%C,
      |                    location=%T.%L,
      |                    %C,
      |                ),
      """.trimMargin(),
      PythonSymbol("sunday", "ParameterSpec"),
      wireName(),
      value,
      PythonSymbol("sunday", "ParameterLocation"),
      location.name,
      PythonCodeBlock.join(optionalArguments, separator = ",\n                    "),
    )
  }

  private fun GeneratedParameter.renderRequestValue(): PythonCodeBlock =
    constantValue?.pythonValueCode() ?: PythonCodeBlock.of("%L", name.pythonIdentifierName)

  private fun GeneratedOperation.renderResponseSpecs(): PythonCodeBlock {
    val variants = responseVariants()
    if (variants.isEmpty()) {
      return PythonCodeBlock.of("(%T(status=None, body_expected=False),)", PythonSymbol("sunday", "ResponseSpec"))
    }
    val specs = variants.map { variant -> variant.renderResponseSpec() }
    val singleVariant = variants.singleOrNull()
    if (singleVariant != null && !singleVariant.hasBody() && singleVariant.response.headers.isEmpty()) {
      return PythonCodeBlock.of("(%C,)", specs.single())
    }
    return PythonCodeBlock.of(
      """
      |(
      |    %C,
      |)
      """.trimMargin(),
      PythonCodeBlock.join(
        specs,
        separator = ",\n    ",
      ),
    )
  }

  private fun GeneratedOperation.renderResponseSpecConstant(): PythonCodeBlock? {
    if (streaming != null || exchange != null) {
      return null
    }
    return PythonCodeBlock.of(
      "%L: tuple[%T[%C], ...] = %C",
      responseSpecsName(),
      PythonSymbol("sunday", "ResponseSpec"),
      renderSuccessType(),
      renderResponseSpecs(),
    )
  }

  private fun GeneratedOperation.responseSpecsName(): String = "_${id.pythonIdentifierName}_responses"

  private fun PythonResponseVariant.renderResponseSpec(): PythonCodeBlock {
    val arguments =
      buildList {
        add(PythonCodeBlock.of("status=%L", response.status?.toString() ?: "None"))
        if (mediaTypes.isNotEmpty()) {
          add(PythonCodeBlock.of("content_types=%C", renderMediaTypes(mediaTypes)))
        }
        if (hasBody()) {
          add(PythonCodeBlock.of("decoder=%L.validate_python", checkNotNull(type).adapterName()))
          if (checkNotNull(type).isBinaryBody()) {
            add(PythonCodeBlock.of("binary_body=True"))
          }
        } else {
          add(PythonCodeBlock.of("body_expected=False"))
        }
        if (response.headers.isNotEmpty()) {
          add(PythonCodeBlock.of("headers=%C", response.renderResponseHeaderSpecs()))
        }
      }
    return if (arguments.size <= 2 && response.headers.isEmpty()) {
      PythonCodeBlock.of(
        "%T(%C)",
        PythonSymbol("sunday", "ResponseSpec"),
        PythonCodeBlock.join(arguments, separator = ", "),
      )
    } else {
      PythonCodeBlock.of(
        "%T(\n" +
          "        %C,\n" +
          "    )",
        PythonSymbol("sunday", "ResponseSpec"),
        PythonCodeBlock.join(arguments, separator = ",\n        "),
      )
    }
  }

  private fun GeneratedTypeRef.isBinaryBody(visited: Set<GeneratedTypeRef> = emptySet()): Boolean {
    if (this in visited) return false
    val declaration = modelProperties.declarationType(this)
    val model = modelProperties.declarationModel(declaration)
    val alternatives =
      when {
        declaration.kind == GeneratedTypeRef.Kind.UNION -> declaration.arguments
        model?.kind == GeneratedModel.Kind.UNION -> model.aliases
        else -> emptyList()
      }
    if (alternatives.isNotEmpty()) {
      return alternatives.all { it.isBinaryBody(visited + this) }
    }
    return declaration.kind == GeneratedTypeRef.Kind.SCALAR &&
      (declaration.name in setOf("file", "binary") || declaration.format.equals("binary", ignoreCase = true))
  }

  private fun GeneratedResponse.renderResponseHeaderSpecs(): PythonCodeBlock {
    if (headers.isEmpty()) {
      return PythonCodeBlock.of("()")
    }
    val specs = headers.map { it.renderResponseHeaderSpec() }
    if (headers.size == 1 && !headers.single().required && headers.single().type.kind != GeneratedTypeRef.Kind.ARRAY) {
      return PythonCodeBlock.of("(%C,)", specs.single())
    }
    return PythonCodeBlock.of(
      """
      |(
      |            %C,
      |        )
      """.trimMargin(),
      PythonCodeBlock.join(specs, separator = ",\n            "),
    )
  }

  private fun GeneratedParameter.renderResponseHeaderSpec(): PythonCodeBlock {
    val repeated = type.kind == GeneratedTypeRef.Kind.ARRAY
    val decodedType = if (repeated) type.arguments.firstOrNull() ?: GeneratedTypeRef.scalar("any") else type
    val optionalArguments =
      listOfNotNull(
        required.takeIf { it }?.let { PythonCodeBlock.of("required=True") },
        repeated.takeIf { it }?.let { PythonCodeBlock.of("repeated=True") },
      )
    if (optionalArguments.isEmpty()) {
      return PythonCodeBlock.of(
        "%T(name=%S, decoder=%L.validate_python)",
        PythonSymbol("sunday", "ResponseHeaderSpec"),
        wireName(),
        decodedType.adapterName(),
      )
    }
    return PythonCodeBlock.of(
      """
      |%T(
      |                name=%S,
      |                decoder=%L.validate_python,
      |                %C,
      |            )
      """.trimMargin(),
      PythonSymbol("sunday", "ResponseHeaderSpec"),
      wireName(),
      decodedType.adapterName(),
      PythonCodeBlock.join(optionalArguments, separator = ",\n                "),
    )
  }

  private fun renderMediaTypes(mediaTypes: List<String>): PythonCodeBlock =
    if (mediaTypes.isEmpty()) {
      PythonCodeBlock.of("()")
    } else {
      PythonCodeBlock.of(
        if (mediaTypes.size == 1) "(%C,)" else "(%C)",
        PythonCodeBlock.join(
          mediaTypes.map { mediaType ->
            PythonCodeBlock.of("%T(%S)", PythonSymbol("sunday", "MediaType"), mediaType)
          },
          separator = ", ",
        ),
      )
    }

  private fun GeneratedService.adapterTypes(): List<GeneratedTypeRef> =
    operations
      .flatMap { operation ->
        val responseTypes =
          operation.responseVariants().mapNotNull { variant ->
            variant.type?.takeUnless { it.isNil() }
          }
        val eventTypes = responseTypes.flatMap { type -> type.eventDiscriminatorMappings().map { it.second } }
        val headerTypes =
          operation.responses.flatMap { response ->
            response.headers.map { header ->
              if (header.type.kind == GeneratedTypeRef.Kind.ARRAY) {
                header.type.arguments.firstOrNull() ?: GeneratedTypeRef.scalar("any")
              } else {
                header.type
              }
            }
          }
        val requestTypes =
          operation.requestBody
            ?.requestVariants()
            .orEmpty()
            .filter { variant -> variant.runtimeType() == null }
            .map { variant -> variant.type }
        responseTypes + eventTypes + headerTypes + requestTypes + operation.validationParameters().map { it.second }
      }
      // Adapters validate present values; callers handle top-level absence separately.
      .map { it.copy(nullable = false) }
      .distinct()

  private fun GeneratedTypeRef.renderAdapterConstant(): PythonCodeBlock {
    val name = adapterName()
    val type = renderClientPythonType(nullable = false)
    val inline =
      PythonCodeBlock.of(
        "%L: %T[%C] = %T(%C)",
        name,
        PythonSymbol("pydantic", "TypeAdapter"),
        type,
        PythonSymbol("pydantic", "TypeAdapter"),
        type,
      )
    return if (inline.render(PythonRenderContext(PythonImportSet())).length <= 120) {
      inline
    } else {
      PythonCodeBlock.of(
        "%L: %T[%C] = %T(\n    %C\n)",
        name,
        PythonSymbol("pydantic", "TypeAdapter"),
        type,
        PythonSymbol("pydantic", "TypeAdapter"),
        type,
      )
    }
  }

  // Reuse precisely the validation expression passed to TypeAdapter, including its symbol origins.
  private fun GeneratedTypeRef.adapterKey(): Pair<String, String> {
    val imports = PythonImportSet()
    val type = renderClientPythonType(nullable = false).render(PythonRenderContext(imports))
    return type to imports.render()
  }

  private fun GeneratedTypeRef.adapterName(): String = adapterNames.getValue(adapterKey())

  private fun GeneratedTypeRef.adapterNameSuggestion(): String =
    "_" +
      when (kind) {
        GeneratedTypeRef.Kind.NAMED -> "named_$name"
        GeneratedTypeRef.Kind.SCALAR -> "scalar_$name"
        GeneratedTypeRef.Kind.ARRAY -> "array_${arguments.firstOrNull()?.adapterNamePart() ?: "object"}"
        GeneratedTypeRef.Kind.MAP -> "map_${arguments.firstOrNull()?.adapterNamePart() ?: "object"}"
        GeneratedTypeRef.Kind.UNION -> "union_${arguments.joinToString("_") { it.adapterNamePart() }}"
      }.pythonIdentifierName +
      "_adapter"

  private fun GeneratedTypeRef.adapterNamePart(): String =
    when (kind) {
      GeneratedTypeRef.Kind.NAMED, GeneratedTypeRef.Kind.SCALAR -> name
      GeneratedTypeRef.Kind.ARRAY -> "array_${arguments.firstOrNull()?.adapterNamePart() ?: "object"}"
      GeneratedTypeRef.Kind.MAP -> "map_${arguments.firstOrNull()?.adapterNamePart() ?: "object"}"
      GeneratedTypeRef.Kind.UNION -> "union_${arguments.joinToString("_") { it.adapterNamePart() }}"
    }

  private fun GeneratedOperation.renderDecoderFunctions(): PythonCodeBlock? {
    if (streaming?.kind == GeneratedStreaming.Kind.EVENT_STREAM) {
      val responseType =
        responseVariants().firstNotNullOfOrNull { variant -> variant.type }
          ?: GeneratedTypeRef.scalar("string")
      if (streaming.eventMode == GeneratedStreaming.EventMode.DISCRIMINATED) {
        val mappings = responseType.eventDiscriminatorMappings()
        val cases =
          mappings.map { (event, type) ->
            PythonCodeBlock.of(
              "    if event.event == %S:\n" +
                "        return %L.validate_json(event.data)",
              event,
              type.adapterName(),
            )
          }
        return PythonCodeBlock.of(
          "def %L(event: %T) -> %C | None:\n" +
            "    if event.data is None:\n" +
            "        raise ValueError(%S)\n" +
            "%C\n" +
            "    %T(__name__).warning(%S, event.event)\n" +
            "    return None",
          eventDecoderName(),
          PythonSymbol("sunday", "ServerSentEvent"),
          responseType.renderClientPythonType(),
          "Server-sent events must contain data",
          PythonCodeBlock.join(cases, separator = "\n"),
          PythonSymbol("logging", "getLogger"),
          "Unknown event type, ignoring event: event=%s",
        )
      }
      return PythonCodeBlock.of(
        """
        def %L(event: %T) -> %C:
            if event.data is None:
                raise ValueError("Server-sent events must contain data")
            return %L.validate_json(event.data)
        """.trimIndent(),
        eventDecoderName(),
        PythonSymbol("sunday", "ServerSentEvent"),
        responseType.renderClientPythonType(),
        responseType.adapterName(),
      )
    }

    return null
  }

  private fun GeneratedOperation.renderSignatureParameters(): PythonCodeBlock {
    val parameters =
      httpParameters()
        .filter { parameter -> parameter.constantValue == null }
    val required =
      parameters
        .filter { parameter ->
          parameter.location == GeneratedParameter.Location.PATH &&
            !parameter.isNullableParameter(GenerationMode.Client)
        }.map { it.renderRequiredParameter() } +
        listOfNotNull(requestBody?.takeIf { it.required }?.renderRequestBodyParameter()) +
        listOfNotNull(
          queryString?.let { type ->
            PythonCodeBlock.of("        query_string: %C,", type.renderClientPythonType(nullable = false))
          },
        ) +
        parameters
          .filter { parameter ->
            !parameter.isNullableParameter(GenerationMode.Client) &&
              parameter.location != GeneratedParameter.Location.PATH
          }.map { it.renderRequiredParameter() }
    val optional =
      parameters.filter { parameter -> parameter.isNullableParameter(GenerationMode.Client) }

    return PythonCodeBlock.join(
      required + listOfNotNull(requestBody?.takeUnless { it.required }?.renderRequestBodyParameter()) +
        optional.map { it.renderOptionalParameter(this) },
      separator = "\n",
    )
  }

  private fun GeneratedParameter.renderRequiredParameter(): PythonCodeBlock =
    PythonCodeBlock.of("        %L: %C,", name.pythonIdentifierName, type.renderClientPythonType(nullable = false))

  private fun GeneratedPayload.renderRequestBodyParameter(): PythonCodeBlock =
    when {
      !required && isPythonStreamingRequestBody ->
        PythonCodeBlock.of("        body: %T | None = None,", PythonSymbol("sunday", "StreamingBody"))
      !required -> PythonCodeBlock.of("        body: %C | None = None,", renderClientBodyType())
      isPythonStreamingRequestBody -> PythonCodeBlock.of("        body: %T,", PythonSymbol("sunday", "StreamingBody"))
      else -> PythonCodeBlock.of("        body: %C,", renderClientBodyType())
    }

  private fun GeneratedPayload.renderClientBodyType(): PythonCodeBlock =
    PythonCodeBlock.join(
      requestVariants()
        .map { variant -> variant.renderClientType() }
        .distinct()
        .map { bodyType -> bodyType },
      separator = " | ",
    )

  private fun GeneratedParameter.renderOptionalParameter(operation: GeneratedOperation): PythonCodeBlock =
    PythonCodeBlock.of(
      "        %L: %C = %C,",
      name.pythonIdentifierName,
      if (type.nullable) {
        type.renderClientPythonType()
      } else {
        PythonCodeBlock.of("%C | None", type.renderClientPythonType(nullable = false))
      },
      if (hasTypedDefault()) PythonCodeBlock.of("%L", operation.defaultName(this)) else renderDefaultValue(),
    )

  private fun GeneratedOperation.defaultName(parameter: GeneratedParameter): String =
    "_${id.pythonIdentifierName}_${parameter.name.pythonIdentifierName}_default"

  private fun GeneratedOperation.defaultPrefix(parameter: GeneratedParameter): PythonCodeBlock =
    PythonCodeBlock.of("%L: %C = ", defaultName(parameter), parameter.type.renderClientPythonType(nullable = false))

  private fun GeneratedParameter.renderDefaultValue(prefix: PythonCodeBlock = PythonCodeBlock.of("")): PythonCodeBlock {
    val value = defaultValue?.pythonValueCode() ?: return PythonCodeBlock.of("None")
    return if (hasTypedDefault()) {
      val function =
        PythonCodeBlock.of(
          "%T(%C).validate_python",
          PythonSymbol("pydantic", "TypeAdapter"),
          type.renderClientPythonType(nullable = false),
        )
      val inline = PythonCodeBlock.of("%C(%C)", function, value)
      val context = PythonRenderContext(PythonImportSet())
      if (prefix.render(context).length + inline.render(context).length <= 120) {
        inline
      } else {
        PythonCodeBlock.of("%C(\n    %C\n)", function, value)
      }
    } else {
      value
    }
  }

  private fun GeneratedOperation.renderSuccessType(): PythonCodeBlock {
    val types = responseVariants().mapNotNull { variant -> variant.type }.distinct()
    if (types.isEmpty()) {
      return PythonCodeBlock.of("None")
    }
    return PythonCodeBlock.join(types.map { it.renderClientPythonType() }, separator = " | ")
  }

  private fun GeneratedOperation.renderRequestBodyType(): PythonCodeBlock =
    when {
      requestBody == null -> PythonCodeBlock.of("None")
      requestBody.isPythonStreamingRequestBody -> PythonCodeBlock.of("%T", PythonSymbol("sunday", "StreamingBody"))
      else -> requestBody.renderClientBodyType()
    }

  private fun GeneratedOperation.renderRequestPayloadFunction(): PythonCodeBlock? {
    val requestBody = requestBody?.takeIf { payload -> payload.payloads.isNotEmpty() } ?: return null
    val bodyType = requestBody.renderClientBodyType()
    return PythonCodeBlock.of(
      "    def %L(\n        self,\n        body: %C,\n    ) -> %T[%C]:\n" +
        "%C\n" +
        "        raise ValueError(%S)",
      requestPayloadFunctionName(),
      bodyType,
      PythonSymbol("sunday", "RequestPayloadSpec"),
      bodyType,
      PythonCodeBlock.join(requestBody.requestVariants().map { it.renderValidationAttempt() }, separator = "\n"),
      "Request body does not match a declared payload for operation '$id'",
    )
  }

  private fun GeneratedOperation.requestPayloadFunctionName(): String = "_request_payload_${id.pythonIdentifierName}"

  private fun GeneratedPayload.hasContentTypePreferences(): Boolean = requestVariants().any { it.mediaTypes.size > 1 }

  private fun GeneratedPayload.requestVariants(): List<PythonRequestVariant> =
    if (payloads.isEmpty()) {
      listOf(PythonRequestVariant(type, mediaTypes))
    } else {
      payloads
        .map { payload -> PythonRequestVariant(payload.type, payload.mediaTypes) }
        .groupBy { it.type to it.runtimeType() }
        .values
        .map { variants -> variants.first().copy(mediaTypes = variants.flatMap { it.mediaTypes }.distinct()) }
    }

  private fun PythonRequestVariant.renderClientType(): PythonCodeBlock =
    when {
      mediaTypes.any { mediaType -> mediaType.startsWith("multipart/", ignoreCase = true) } ->
        PythonCodeBlock.of("%T", PythonSymbol("sunday", "MultipartBody"))
      mediaTypes.any { mediaType -> mediaType.equals("application/json-patch+json", ignoreCase = true) } ->
        PythonCodeBlock.of("%T", PythonSymbol("sunday", "PatchDocument"))
      else -> type.renderClientPythonType(nullable = false)
    }

  private fun PythonRequestVariant.renderValidationAttempt(): PythonCodeBlock {
    val runtimeType = runtimeType()
    return if (runtimeType != null) {
      PythonCodeBlock.of(
        "        if isinstance(body, %T):\n" +
          "            return %T(\n" +
          "                body=body,\n" +
          "                content_types=%C,\n" +
          "            )",
        runtimeType,
        PythonSymbol("sunday", "RequestPayloadSpec"),
        renderRequestContentTypes(mediaTypes, "                "),
      )
    } else {
      PythonCodeBlock.of(
        "        try:\n" +
          "            %L.validate_python(body)\n" +
          "        except %T:\n" +
          "            pass\n" +
          "        else:\n" +
          "            return %T(\n" +
          "                body=body,\n" +
          "                content_types=%C,\n" +
          "                body_adapter=%L,\n" +
          "            )",
        this.type.adapterName(),
        PythonSymbol("pydantic", "ValidationError"),
        PythonSymbol("sunday", "RequestPayloadSpec"),
        renderRequestContentTypes(mediaTypes, "                "),
        this.type.adapterName(),
      )
    }
  }

  private fun renderRequestContentTypes(
    mediaTypes: List<String>,
    indent: String,
  ): PythonCodeBlock {
    if (mediaTypes.size < 2) return renderMediaTypes(mediaTypes)
    val arguments = mediaTypes.distinct().map { PythonCodeBlock.of("%T(%S)", PythonSymbol("sunday", "MediaType"), it) }
    return PythonCodeBlock.of(
      "self._preferred_content_types(\n$indent    %C,\n$indent)",
      PythonCodeBlock.join(arguments, ",\n$indent    "),
    )
  }

  private fun PythonRequestVariant.runtimeType(): PythonSymbol? =
    when {
      mediaTypes.any { mediaType -> mediaType.startsWith("multipart/", ignoreCase = true) } ->
        PythonSymbol("sunday", "MultipartBody")
      mediaTypes.any { mediaType -> mediaType.equals("application/json-patch+json", ignoreCase = true) } ->
        PythonSymbol("sunday", "PatchDocument")
      else -> null
    }

  private fun GeneratedTypeRef.renderClientPythonType(nullable: Boolean = true): PythonCodeBlock {
    val type =
      when (kind) {
        GeneratedTypeRef.Kind.NAMED ->
          PythonCodeBlock.of(
            "%T",
            declarationImports
              .symbol(
                model(this)?.pythonModule(packageName) ?: "$packageName.models",
                name.pythonTypeName,
              ).let { if (it.module == "$packageName.models") it.copy(module = ".models") else it },
          )
        GeneratedTypeRef.Kind.ARRAY ->
          PythonCodeBlock.of(
            "%L[%C]",
            if (collection?.name == "SET") "set" else "list",
            arguments.firstOrNull()?.renderClientPythonType(nullable = false) ?: PythonCodeBlock.of("object"),
          )
        GeneratedTypeRef.Kind.MAP ->
          PythonCodeBlock.of(
            "dict[str, %C]",
            arguments.firstOrNull()?.renderClientPythonType(nullable = false) ?: PythonCodeBlock.of("object"),
          )
        GeneratedTypeRef.Kind.UNION ->
          if (arguments.isEmpty()) {
            PythonCodeBlock.of("object")
          } else {
            PythonCodeBlock.join(arguments.map { it.renderClientPythonType(nullable = false) }, separator = " | ")
          }
        GeneratedTypeRef.Kind.SCALAR -> renderPythonType(nullable = false)
      }
    return if (nullable && this.nullable) PythonCodeBlock.of("%C | None", type) else type
  }

  private fun GeneratedOperation.successResponses(): List<GeneratedResponse> =
    responses.filter { response -> response.status == null || response.status in 200..299 }

  private fun GeneratedOperation.eventDecoderName(): String = "_decode_${id.pythonIdentifierName}_event"

  private fun PythonResponseVariant.hasBody(): Boolean = type != null && !type.isNil()

  private fun GeneratedOperation.responseVariants(): List<PythonResponseVariant> =
    successResponses().flatMapIndexed { responseIndex, response ->
      if (response.payloads.isEmpty()) {
        listOf(PythonResponseVariant(response, response.type, response.mediaTypes, responseIndex, 0))
      } else {
        response.payloads.mapIndexed { payloadIndex, payload ->
          PythonResponseVariant(response, payload.type, payload.mediaTypes, responseIndex, payloadIndex)
        }
      }
    }

  private fun GeneratedTypeRef.isNil(): Boolean = kind == GeneratedTypeRef.Kind.SCALAR && name == "nil"

  private fun GeneratedOperation.httpMethod(): String =
    when {
      method.equals("SUBSCRIBE", ignoreCase = true) -> "GET"
      method.equals("PUBLISH", ignoreCase = true) -> "POST"
      else -> method.uppercase()
    }

  private fun GeneratedOperation.httpParameters(): List<GeneratedParameter> =
    parameters.filter { parameter ->
      parameter.location in
        setOf(
          GeneratedParameter.Location.PATH,
          GeneratedParameter.Location.QUERY,
          GeneratedParameter.Location.HEADER,
          GeneratedParameter.Location.COOKIE,
        )
    }

  private fun GeneratedOperation.validationParameters(): List<Pair<String, GeneratedTypeRef>> =
    httpParameters()
      .filter { it.constantValue == null && it.type.kind != GeneratedTypeRef.Kind.SCALAR }
      .map { it.name.pythonIdentifierName to it.type } + listOfNotNull(queryString?.let { "query_string" to it })

  private fun GeneratedOperation.requestParameters(): List<GeneratedParameter> {
    val templateVariables = rfc6570Variables()
    return httpParameters().filterNot { parameter -> parameter.wireName() in templateVariables }
  }

  private fun GeneratedOperation.renderPathTemplate(): PythonCodeBlock =
    if (rfc6570Variables().isEmpty()) {
      PythonCodeBlock.of("%S", path)
    } else {
      PythonCodeBlock.of("%T(%S)", PythonSymbol("sunday", "URITemplate"), path)
    }

  private fun GeneratedOperation.renderTemplateParameterArgument(): PythonCodeBlock {
    val variables = rfc6570Variables()
    if (variables.isEmpty()) {
      return PythonCodeBlock.of("")
    }
    val values =
      httpParameters()
        .filter { parameter -> parameter.wireName() in variables }
        .map { parameter ->
          val value = parameter.renderRequestValue()
          PythonCodeBlock.of("%S: %C", parameter.wireName(), value)
        }
    return PythonCodeBlock.of(
      "            template_parameters={%C},\n",
      PythonCodeBlock.join(values, separator = ", "),
    )
  }

  private fun GeneratedOperation.rfc6570Variables(): Set<String> =
    RFC6570_EXPRESSION
      .findAll(path)
      .map { match -> match.groupValues[1] }
      .filter { expression -> expression.isRfc6570Expression() }
      .flatMap { expression ->
        expression
          .trimStart('+', '#', '.', '/', ';', '?', '&')
          .splitToSequence(',')
          .map { variable -> variable.substringBefore('*').substringBefore(':') }
      }.toSet()

  private fun String.isRfc6570Expression(): Boolean =
    firstOrNull() in setOf('+', '#', '.', '/', ';', '?', '&') || contains(',') || contains('*') || contains(':')

  private fun GeneratedTypeRef.eventDiscriminatorMappings(): List<Pair<String, GeneratedTypeRef>> {
    if (kind == GeneratedTypeRef.Kind.NAMED) {
      val mappings = model(this)?.discriminatorMappings.orEmpty()
      if (mappings.isNotEmpty()) {
        return mappings.toList()
      }
    }
    return flattenedUnionTypes()
      .filter { type -> type.kind == GeneratedTypeRef.Kind.NAMED }
      .map { type ->
        (model(type)?.discriminatorValue ?: type.name.pythonTypeName) to type
      }
  }

  private fun GeneratedOperation.hasSignatureParameters(): Boolean =
    httpParameters().any { parameter -> parameter.constantValue == null } || requestBody != null || queryString != null

  private fun GeneratedParameter.wireName(): String = serializationName ?: name

  private fun String?.renderParameterStyle(): PythonCodeBlock =
    when (this) {
      null -> PythonCodeBlock.of("None")
      "simple" -> PythonCodeBlock.of("%T.SIMPLE", PythonSymbol("sunday", "ParameterStyle"))
      "label" -> PythonCodeBlock.of("%T.LABEL", PythonSymbol("sunday", "ParameterStyle"))
      "matrix" -> PythonCodeBlock.of("%T.MATRIX", PythonSymbol("sunday", "ParameterStyle"))
      "form" -> PythonCodeBlock.of("%T.FORM", PythonSymbol("sunday", "ParameterStyle"))
      "spaceDelimited" -> PythonCodeBlock.of("%T.SPACE_DELIMITED", PythonSymbol("sunday", "ParameterStyle"))
      "pipeDelimited" -> PythonCodeBlock.of("%T.PIPE_DELIMITED", PythonSymbol("sunday", "ParameterStyle"))
      "deepObject" -> PythonCodeBlock.of("%T.DEEP_OBJECT", PythonSymbol("sunday", "ParameterStyle"))
      else -> genError("Unsupported Python parameter style '$this'")
    }

  private fun Boolean?.pythonBoolean(): String = if (this == true) "True" else "False"

  private fun Boolean.pythonBoolean(): String = if (this) "True" else "False"

  private val GeneratedPayload?.isPythonStreamingRequestBody: Boolean
    get() = this?.streaming?.enabledFor(GenerationMode.Client) == true

  private companion object {
    val RFC6570_EXPRESSION = Regex("\\{([^}]+)}")
  }
}

private data class PythonResponseVariant(
  val response: GeneratedResponse,
  val type: GeneratedTypeRef?,
  val mediaTypes: List<String>,
  val responseIndex: Int,
  val payloadIndex: Int,
)

private data class PythonRequestVariant(
  val type: GeneratedTypeRef,
  val mediaTypes: List<String>,
)
