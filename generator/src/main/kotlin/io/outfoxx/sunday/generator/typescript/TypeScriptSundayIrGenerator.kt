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

package io.outfoxx.sunday.generator.typescript

import io.outfoxx.sunday.generator.GenerationMode
import io.outfoxx.sunday.generator.PayloadUse
import io.outfoxx.sunday.generator.genError
import io.outfoxx.sunday.generator.ir.GeneratedApi
import io.outfoxx.sunday.generator.ir.GeneratedCollectionKind
import io.outfoxx.sunday.generator.ir.GeneratedExchange
import io.outfoxx.sunday.generator.ir.GeneratedModel
import io.outfoxx.sunday.generator.ir.GeneratedModelProperty
import io.outfoxx.sunday.generator.ir.GeneratedNullify
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedParameter
import io.outfoxx.sunday.generator.ir.GeneratedPatchModels
import io.outfoxx.sunday.generator.ir.GeneratedPayload
import io.outfoxx.sunday.generator.ir.GeneratedProblem
import io.outfoxx.sunday.generator.ir.GeneratedResponse
import io.outfoxx.sunday.generator.ir.GeneratedSecurityBinding
import io.outfoxx.sunday.generator.ir.GeneratedServer
import io.outfoxx.sunday.generator.ir.GeneratedService
import io.outfoxx.sunday.generator.ir.GeneratedStreaming
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.allowsUnknown
import io.outfoxx.sunday.generator.ir.emit.GeneratedApiIndex
import io.outfoxx.sunday.generator.ir.emit.GeneratedClientConfiguration
import io.outfoxx.sunday.generator.ir.emit.GeneratedClientSecurity
import io.outfoxx.sunday.generator.ir.emit.GeneratedDiscriminatorFallback
import io.outfoxx.sunday.generator.ir.emit.GeneratedMediaSelection
import io.outfoxx.sunday.generator.ir.emit.GeneratedModelProperties
import io.outfoxx.sunday.generator.ir.emit.GeneratedNominalTypes
import io.outfoxx.sunday.generator.ir.emit.clientConfigurations
import io.outfoxx.sunday.generator.ir.emit.clientConstructorSecurity
import io.outfoxx.sunday.generator.ir.emit.clientFactoryAlternatives
import io.outfoxx.sunday.generator.ir.emit.clientFactoryProfiles
import io.outfoxx.sunday.generator.ir.emit.clientFactorySecurity
import io.outfoxx.sunday.generator.ir.emit.credentialTransport
import io.outfoxx.sunday.generator.ir.emit.defaultMediaSelection
import io.outfoxx.sunday.generator.ir.emit.discriminatorChildren
import io.outfoxx.sunday.generator.ir.emit.discriminatorFallbackOrNull
import io.outfoxx.sunday.generator.ir.emit.enabledFor
import io.outfoxx.sunday.generator.ir.emit.explicitContentTypes
import io.outfoxx.sunday.generator.ir.emit.externalDiscriminatorFallbackOrNull
import io.outfoxx.sunday.generator.ir.emit.flattenedUnionTypes
import io.outfoxx.sunday.generator.ir.emit.isNoContent
import io.outfoxx.sunday.generator.ir.emit.modelOrNull
import io.outfoxx.sunday.generator.ir.emit.operationParameterViews
import io.outfoxx.sunday.generator.ir.emit.orderedDefaultMediaTypes
import io.outfoxx.sunday.generator.ir.emit.primarySuccessResponse
import io.outfoxx.sunday.generator.ir.emit.problemOrNull
import io.outfoxx.sunday.generator.ir.emit.referencedProblems
import io.outfoxx.sunday.generator.ir.emit.referencedSchemaProblems
import io.outfoxx.sunday.generator.ir.emit.requireCompatibleAggregate
import io.outfoxx.sunday.generator.ir.emit.requireNoUnsupportedPolicies
import io.outfoxx.sunday.generator.ir.emit.resolvedTypeUri
import io.outfoxx.sunday.generator.ir.emit.target
import io.outfoxx.sunday.generator.ir.emit.validateSchemaProblemResponses
import io.outfoxx.sunday.generator.ir.emit.withLocation
import io.outfoxx.sunday.generator.ir.resolveProblemUris
import io.outfoxx.sunday.generator.outputOrigin
import io.outfoxx.sunday.generator.requireBrokerServicesSupported
import io.outfoxx.sunday.generator.typescript.utils.ABORT_SIGNAL
import io.outfoxx.sunday.generator.typescript.utils.ASYNC_ITERABLE
import io.outfoxx.sunday.generator.typescript.utils.CONSTRUCT_VALIDATED_MODEL
import io.outfoxx.sunday.generator.typescript.utils.CREATE_NULLABLE_OPERATION
import io.outfoxx.sunday.generator.typescript.utils.CREATE_OPERATION
import io.outfoxx.sunday.generator.typescript.utils.CREATE_PROBLEM_CODEC
import io.outfoxx.sunday.generator.typescript.utils.CREATE_STREAMING_OPERATION
import io.outfoxx.sunday.generator.typescript.utils.DEFINE_MODEL_SCHEMA
import io.outfoxx.sunday.generator.typescript.utils.DEFINE_SCHEMA
import io.outfoxx.sunday.generator.typescript.utils.EVENT_SOURCE
import io.outfoxx.sunday.generator.typescript.utils.LOCAL_DATE
import io.outfoxx.sunday.generator.typescript.utils.LOCAL_DATETIME
import io.outfoxx.sunday.generator.typescript.utils.LOCAL_TIME
import io.outfoxx.sunday.generator.typescript.utils.MEDIA_TYPE
import io.outfoxx.sunday.generator.typescript.utils.NULLABLE_OPERATION
import io.outfoxx.sunday.generator.typescript.utils.OFFSET_DATETIME
import io.outfoxx.sunday.generator.typescript.utils.OPERATION
import io.outfoxx.sunday.generator.typescript.utils.PARTIAL
import io.outfoxx.sunday.generator.typescript.utils.PROBLEM
import io.outfoxx.sunday.generator.typescript.utils.PROBLEM_WIRE_SCHEMA
import io.outfoxx.sunday.generator.typescript.utils.RESPONSE
import io.outfoxx.sunday.generator.typescript.utils.SCHEMA_LIKE
import io.outfoxx.sunday.generator.typescript.utils.SCHEMA_OUTPUT
import io.outfoxx.sunday.generator.typescript.utils.SCHEMA_RUNTIME
import io.outfoxx.sunday.generator.typescript.utils.STREAMING_BODY
import io.outfoxx.sunday.generator.typescript.utils.STREAMING_OPERATION
import io.outfoxx.sunday.generator.typescript.utils.TRANSPORT
import io.outfoxx.sunday.generator.typescript.utils.TRANSPORT_REQUEST
import io.outfoxx.sunday.generator.typescript.utils.TypeScriptPatchHelpers
import io.outfoxx.sunday.generator.typescript.utils.URL_TEMPLATE
import io.outfoxx.sunday.generator.typescript.utils.URL_TYPE
import io.outfoxx.sunday.generator.typescript.utils.VALIDATE_MODEL_CONSTRUCTION
import io.outfoxx.sunday.generator.typescript.utils.Z
import io.outfoxx.sunday.generator.typescript.utils.isNullable
import io.outfoxx.sunday.generator.typescript.utils.isOptional
import io.outfoxx.sunday.generator.typescript.utils.isUndefinable
import io.outfoxx.sunday.generator.typescript.utils.nonNullable
import io.outfoxx.sunday.generator.typescript.utils.nonOptional
import io.outfoxx.sunday.generator.typescript.utils.nonUndefinable
import io.outfoxx.sunday.generator.typescript.utils.nullable
import io.outfoxx.sunday.generator.typescript.utils.quotedIfNotTypeScriptIdentifier
import io.outfoxx.sunday.generator.typescript.utils.recordType
import io.outfoxx.sunday.generator.typescript.utils.typeScriptIdentifierName
import io.outfoxx.sunday.generator.typescript.utils.undefinable
import io.outfoxx.sunday.generator.utils.camelCaseToKebabCase
import io.outfoxx.sunday.generator.utils.enumUpperCamelCase
import io.outfoxx.sunday.generator.utils.toLowerCamelCase
import io.outfoxx.sunday.generator.utils.toUpperCamelCase
import io.outfoxx.typescriptpoet.AnyTypeSpecBuilder
import io.outfoxx.typescriptpoet.ClassSpec
import io.outfoxx.typescriptpoet.CodeBlock
import io.outfoxx.typescriptpoet.CodeBlock.Companion.joinToCode
import io.outfoxx.typescriptpoet.EnumSpec
import io.outfoxx.typescriptpoet.FunctionSpec
import io.outfoxx.typescriptpoet.InterfaceSpec
import io.outfoxx.typescriptpoet.Modifier
import io.outfoxx.typescriptpoet.ModuleSpec
import io.outfoxx.typescriptpoet.NameAllocator
import io.outfoxx.typescriptpoet.ParameterSpec
import io.outfoxx.typescriptpoet.PropertySpec
import io.outfoxx.typescriptpoet.SymbolSpec
import io.outfoxx.typescriptpoet.TypeAliasSpec
import io.outfoxx.typescriptpoet.TypeName
import io.outfoxx.typescriptpoet.TypeName.Companion.ARRAY
import io.outfoxx.typescriptpoet.TypeName.Companion.ARRAY_BUFFER
import io.outfoxx.typescriptpoet.TypeName.Companion.BOOLEAN
import io.outfoxx.typescriptpoet.TypeName.Companion.NUMBER
import io.outfoxx.typescriptpoet.TypeName.Companion.PROMISE
import io.outfoxx.typescriptpoet.TypeName.Companion.SET
import io.outfoxx.typescriptpoet.TypeName.Companion.STRING
import io.outfoxx.typescriptpoet.TypeName.Companion.VOID
import io.outfoxx.typescriptpoet.TypeName.Companion.bound
import io.outfoxx.typescriptpoet.TypeName.Companion.parameterizedType
import io.outfoxx.typescriptpoet.TypeName.Companion.typeVariable
import io.outfoxx.typescriptpoet.tag

/**
 * TypeScript/Sunday service generator that renders service declarations from Sunday IR.
 */
class TypeScriptSundayIrGenerator(
  sourceApi: GeneratedApi,
  private val typeRegistry: TypeScriptTypeOutputRegistry,
  private val options: TypeScriptSundayOptions,
) {

  private val api =
    io.outfoxx.sunday.generator.ir
      .GeneratedPlacementResolver(
        sourceApi.placementConfiguration,
        generationLanguage = "typescript",
      ).resolve(sourceApi)
      .resolveProblemUris(options.defaultProblemBaseUri)
      .let {
        it.copy(
          models =
            io.outfoxx.sunday.generator.ir.GeneratedProblemModels.normalizeFields(
              GeneratedPatchModels.normalizeFields(it.models),
            ),
        )
      }

  private val patchSupportNames by lazy {
    api.models
      .filter { model -> api.models.any { it.patchOf?.let(index::modelOrNull) == model } }
      .groupBy { it.patchSupportModule() }
      .flatMap { (module, models) ->
        val names = NameAllocator()
        (
          api.models
            .filter { it.patchSupportModule() == module }
            .map { it.typeName(it.name.toUpperCamelCase()).simpleName() } +
            reservedHelperNames[module].orEmpty()
        ).distinct()
          .forEach { names.newName(it) }
        val simpleName = names.newName("MergePatchSupport")
        val path = listOfNotNull(module, simpleName.camelCaseToKebabCase()).joinToString("/")
        val name = typeRegistry.generatedTypeName(simpleName, path)
        models.map { it to name }
      }.toMap()
  }

  private val reservedHelperNames by lazy {
    buildList {
      val services = api.typeScriptSundayServices()
      api.problems.forEach {
        add(it.target("typescript", "typescript")?.modelModuleName to it.name.toUpperCamelCase())
      }
      services.forEach { add(it.targets["typescript"]?.moduleName to it.typeSimpleName()) }
      if (options.aggregateServices && services.size > 1) add(null to aggregateServiceTypeName().simpleName())
      clientConfigurations.forEach { add(api.targets["typescript"]?.moduleName to it.name) }
    }.groupBy({ it.first }, { it.second })
  }

  private fun GeneratedModel.patchSupportModule(): String? {
    nested?.enclosedIn?.modelOrNull(index)?.let { return it.patchSupportModule() }
    return target("typescript", "typescript")?.let { it.modelModuleName ?: it.moduleName }
  }

  private fun patchSupportName(model: GeneratedModel): TypeName.Standard {
    val original = model.patchOf?.let { requireNotNull(index.modelOrNull(it)) } ?: model
    return patchSupportNames.getValue(original)
  }

  private val transportTypeVariable = typeVariable("Factory", bound(TypeName.implicit("SundayTransport")))

  private val defaultMediaTypes = api.orderedDefaultMediaTypes(options.defaultMediaTypes)
  private val index = GeneratedApiIndex(this.api)
  private val modelProperties = GeneratedModelProperties(index::modelOrNull)
  private val nominalTypes = GeneratedNominalTypes(index::modelOrNull)
  private val discriminatorFallbacks: Map<GeneratedModel, GeneratedDiscriminatorFallback> by lazy {
    buildList {
      api.models.mapNotNullTo(this) { model -> model.discriminatorFallbackOrNull(index) }
      api.models.forEach { owner ->
        owner.properties.mapNotNullTo(this) { property ->
          property.externalDiscriminatorFallbackOrNull(owner, index)
        }
      }
    }.associateBy { fallback -> fallback.hierarchy }
  }
  private val securityByService = mutableMapOf<TypeName.Standard, Map<GeneratedOperation, GeneratedClientSecurity?>>()
  private val generatedDiscriminatorFallbacks = mutableSetOf<GeneratedModel>()
  private val typeScriptEnumEntriesByModel = mutableMapOf<GeneratedModel, List<TypeScriptEnumEntry>>()

  private fun GeneratedModel.modelOutputOrigin() =
    outputOrigin(api) { model, category ->
      if (model.isProblemModel()) io.outfoxx.sunday.generator.GeneratedTypeCategory.Problem else category
    }

  /** Generates TypeScript/Sunday service types from IR and registers them in the type registry. */
  fun generateServiceTypes() {
    index.validateSchemaProblemResponses()
    typeRegistry.outputOwnership.current = api.outputOrigin()
    api.models.forEach { model ->
      typeRegistry.outputOwnership.bind(model.typeName(model.name.toUpperCamelCase()), model.modelOutputOrigin())
    }

    options.requireBrokerServicesSupported("TypeScript/Sunday")
    val services = api.typeScriptSundayServices()
    services.requireNoUnsupportedPolicies(options.generationContext(GenerationMode.Client), "TypeScript/Sunday")

    registerCompanionSchemaTypes()
    generateModelTypes()
    generateProblemTypes(services)
    generateClientConfigurations()

    val serviceTypes =
      services.map { service ->
        val serviceSimpleName = service.typeSimpleName()
        val modulePath =
          resolveServiceModulePath(
            serviceSimpleName,
            service.targets["typescript"]?.moduleName,
          )
        val serviceTypeName = typeRegistry.generatedTypeName(serviceSimpleName, modulePath)

        securityByService[serviceTypeName] =
          service.operations.associateWith {
            api.clientConstructorSecurity(
              service,
              it,
              options.generationContext(GenerationMode.Client),
              options.generateClientConfig,
            )
          }
        typeRegistry.outputOwnership.bind(serviceTypeName, service.outputOrigin(api))
        val serviceType = generateServiceType(serviceTypeName, service)
        typeRegistry.addServiceType(serviceTypeName, serviceType.interfaceBuilder, serviceType.extras)
        GeneratedTypeScriptService(service, serviceTypeName)
      }

    if (options.aggregateServices && serviceTypes.size > 1) {
      if (options.generateClientConfig) clientConfigurations.requireCompatibleAggregate(serviceTypes.map { it.service })
      val aggregateTypeName = aggregateServiceTypeName()
      if (serviceTypes.any { serviceType -> serviceType.typeName == aggregateTypeName }) {
        error(
          "Cannot generate TypeScript/Sunday aggregate service '$aggregateTypeName' because it matches a generated service",
        )
      }
      val aggregateType = generateAggregateServiceType(aggregateTypeName, serviceTypes)
      typeRegistry.addServiceType(aggregateTypeName, aggregateType.interfaceBuilder, aggregateType.extras)
    }
  }

  private fun GeneratedApi.typeScriptSundayServices(): List<GeneratedService> =
    services
      .mapNotNull { service ->
        service
          .copy(operations = service.operations.filter { operation -> operation.isTypeScriptSundayOperation() })
          .withTypeScriptSundayBaseUri()
          .takeIf { filtered -> filtered.operations.isNotEmpty() }
      }

  private fun GeneratedOperation.isTypeScriptSundayOperation(): Boolean =
    method !in asyncApiOperationMethods ||
      (path.startsWith("/") && !hasNonHttpProtocolBinding())

  private fun GeneratedService.withTypeScriptSundayBaseUri(): GeneratedService =
    takeUnless { service ->
      service.operations.any { operation -> operation.isHttpPathAsyncApiOperation() } &&
        service.baseUri?.hasHttpScheme() != true
    }
      ?: copy(
        baseUri =
          api
            .protocol
            ?.servers
            ?.firstOrNull { server -> server.isHttpServer() }
            ?.url
            ?: baseUri,
      )

  private fun GeneratedOperation.isHttpPathAsyncApiOperation(): Boolean =
    method in asyncApiOperationMethods &&
      path.startsWith("/") &&
      !hasNonHttpProtocolBinding()

  private fun GeneratedOperation.hasNonHttpProtocolBinding(): Boolean =
    protocol
      ?.bindings
      .orEmpty()
      .any { binding -> !binding.protocol.isHttpProtocol() }

  private fun String.hasHttpScheme(): Boolean =
    startsWith("http://", ignoreCase = true) || startsWith("https://", ignoreCase = true)

  private fun String.isHttpProtocol(): Boolean = equals("http", ignoreCase = true) || equals("https", ignoreCase = true)

  private fun GeneratedServer.isHttpServer(): Boolean =
    protocol?.isHttpProtocol() == true ||
      url.hasHttpScheme()

  private fun generateProblemTypes(services: List<GeneratedService>) {
    (if (api.services.isEmpty()) api.problems else services.flatMap { service -> service.referencedProblems(index) })
      .distinctBy { problem -> Triple(problem.name, problem.sourceName, problem.source) }
      .forEach { problem -> generateProblemType(problem) }
  }

  private fun registerCompanionSchemaTypes() {
    api.models
      .filter { model ->
        model.kind == GeneratedModel.Kind.OBJECT &&
          model.scope == null &&
          model.isProblemModel() &&
          model.isInDiscriminatedHierarchy()
      }.forEach { model ->
        typeRegistry.addCompanionSchemaType(model.typeName(model.name.toUpperCamelCase()))
      }
  }

  private fun GeneratedModel.isInDiscriminatedHierarchy(): Boolean = rootModel()?.discriminator != null

  private fun generateModelTypes() {
    api.models.filter { it.target("typescript", "typescript")?.typeName != null }.forEach { model ->
      val type = model.typeName(model.name.toUpperCamelCase())
      typeRegistry.addExternalType(type, type.sibling("Schema"))
    }
    patchSupportNames.entries.groupBy({ it.value }, { it.key }).forEach { (name, models) ->
      val (type, code) = TypeScriptPatchHelpers.support(name)
      val consumers = models + api.models.filter { it.patchOf?.let(index::modelOrNull) in models }
      typeRegistry.outputOwnership.bindShared(name, consumers.map { it.modelOutputOrigin() })
      typeRegistry.addModelType(name, type, listOf(code))
    }
    api.models
      .filter { model ->
        model.scope == null
      }.forEach { model ->
        generateDiscriminatorFallbackType(model)
        when {
          model.target("typescript", "typescript")?.typeName != null -> Unit
          model.nominal -> generateNominalModelType(model)
          model.kind == GeneratedModel.Kind.ENUM -> generateSharedEnumModelType(model)
          model.kind == GeneratedModel.Kind.OBJECT -> generateSharedObjectModelType(model)
          model.kind == GeneratedModel.Kind.UNION -> generateSharedUnionModelType(model)
          else -> Unit
        }
      }
  }

  private val clientSettingsType = TypeName.namedImport("ClientSettings", "@outfoxx/sunday")
  private val clientConfigurations by lazy {
    if (options.generateClientConfig) api.clientConfigurations(api.typeScriptSundayServices()) else emptyList()
  }

  private fun GeneratedClientConfiguration.typeName(): TypeName.Standard =
    typeRegistry.generatedTypeName(name, resolveServiceModulePath(name, api.targets["typescript"]?.moduleName))

  private fun generateClientConfigurations() {
    clientConfigurations.forEach { plan ->
      val typeName = plan.typeName()
      val builder =
        InterfaceSpec
          .builder(plan.name)
          .addTSDoc("Server variables for ${plan.name}.")
          .addProperty(
            PropertySpec
              .builder("serverId", TypeName.implicit(CodeBlock.of("%S", plan.discriminator).toString()), false)
              .optional(clientConfigurations.size == 1)
              .build(),
          )
      if (plan.requiresDocumentBaseUri) {
        builder.addProperty(
          PropertySpec.builder("documentBaseURL", STRING, false).build(),
        )
      }
      plan.variables.forEach { variable ->
        val doc =
          variable.documentation?.description ?: "Server variable '${variable.serializationName ?: variable.name}'."
        builder.addProperty(
          PropertySpec
            .builder(variable.name.typeScriptIdentifierName, variable.type.typeName(typeName), false)
            .addTSDoc(doc)
            .optional(variable.defaultValue != null)
            .build(),
        )
      }
      typeRegistry.addServiceType(typeName, builder)
    }
  }

  private fun GeneratedService.configurationFactory(
    serviceTypeName: TypeName.Standard,
    serviceClassName: TypeName.Standard,
    services: List<GeneratedService> = listOf(this),
  ): CodeBlock? {
    val plans = clientConfigurations.filter { plan -> services.all { it.name in plan.services } }
    if (plans.isEmpty()) return null
    val profiles = api.clientFactoryProfiles(services, options.profile)
    val securities =
      profiles.associateWith {
        api.clientFactorySecurity(
          services,
          it,
          plans.map { plan ->
            plan.server
          },
        )
      }
    val schemes =
      securities.values
        .flatMap { it.values.flatten() }
        .flatMap { it.schemes.values }
        .distinctBy { it.name }
    val configType = plans.map { CodeBlock.of("%T", it.typeName()) }.joinToCode(" | ")
    val builder = CodeBlock.builder()
    val credentialsName = "${serviceTypeName.simpleName()}Credentials"
    val alternativeName = "${serviceTypeName.simpleName()}SecurityAlternative"
    val alternatives = securities.values.clientFactoryAlternatives()
    builder.add(
      "/** Complete scheme-and-scope alternatives accepted by this service. */\nexport enum %L {%>\n",
      alternativeName,
    )
    alternatives.forEach { builder.add("%L = %S,\n", it.name, it.name) }
    builder.add("%<}\n")

    builder.add(
      "/** API scheme credentials used by configuration factories. */\nexport interface %L {%>\n",
      credentialsName,
    )
    schemes.forEach { scheme ->
      val credential =
        when (scheme.type) {
          "apiKey" -> "ApiKeyCredentials"
          "oauth2", "openIdConnect" -> "OAuthCredentials"
          "http" -> if (scheme.scheme.equals("basic", true)) "BasicCredentials" else "BearerCredentials"
          else -> "ProviderCredentials"
        }
      builder.add(
        "readonly %S?: %T | %T;\n",
        scheme.name,
        TypeName.namedImport(credential, "@outfoxx/sunday"),
        TypeName.namedImport("ProviderCredentials", "@outfoxx/sunday"),
      )
    }
    builder.add("%<}\n")
    builder.add("/** Constructs a client from an existing application transport. */\n")
    builder.add(
      "export function %L<Factory extends SundayTransport>(transport: Factory, options?: %T, clientSettings?: %T): %T<Factory>;\n",
      serviceTypeName.factoryFunctionName,
      serviceOptionsType(),
      clientSettingsType,
      serviceTypeName,
    )
    builder.add("/** Resolves a server and invokes the application's transport factory exactly once. */\n")
    builder.add(
      "export function %L<Factory extends SundayTransport>(config: %L, transportFactory: (settings: %T) => Factory, options?: %T & { credentials?: %L; securityProfile?: string | null; securitySelection?: {readonly [operation: string]: $alternativeName} }): %T<Factory>;\n",
      serviceTypeName.factoryFunctionName,
      configType,
      clientSettingsType,
      serviceOptionsType(),
      credentialsName,
      serviceTypeName,
    )
    builder.add(
      "export function %L<Factory extends SundayTransport>(input: Factory | %L, factoryOrOptions?: ((settings: %T) => Factory) | %T, options?: %T & { credentials?: %L; securityProfile?: string | null; securitySelection?: {readonly [operation: string]: $alternativeName} } | %T): %T<Factory> {%>\n",
      serviceTypeName.factoryFunctionName,
      configType,
      clientSettingsType,
      serviceOptionsType(),
      serviceOptionsType(),
      credentialsName,
      clientSettingsType,
      serviceTypeName,
    )
    builder.add(
      "if (typeof factoryOrOptions !== 'function') return new %T(input as Factory, factoryOrOptions, options instanceof %T ? options : undefined);\nif (options instanceof %T) throw new Error('Unexpected client settings for configuration factory');\n",
      serviceClassName,
      clientSettingsType,
      clientSettingsType,
    )
    builder.add(
      "const config = input as %L;\nlet endpoint: string;\nlet defaultProfile: string | undefined;\n",
      configType,
    )
    builder.add(
      "switch (config.serverId%L) {%>\n",
      if (clientConfigurations.size ==
        1
      ) {
        CodeBlock.of(" ?? %S", plans.first().discriminator)
      } else {
        ""
      },
    )
    plans.forEach { plan ->
      builder.add("case %S: {%>\nconst values = config as %T;\n", plan.discriminator, plan.typeName())
      plan.variables.forEachIndexed { i, variable ->
        builder.add("const variable%L = values.%L", i, variable.name.typeScriptIdentifierName)
        variable.defaultValue?.let { builder.add(" ?? %L", variable.defaultValueCode(plan.typeName(), it)) }
        builder.add(";\n")
        val scalar =
          when (variable.type.name) {
            "integer", "number" -> "number"
            "boolean" -> "boolean"
            else -> "string"
          }
        builder.add(
          "if (typeof variable%L !== %S) throw new globalThis.TypeError(%S);\n",
          i,
          scalar,
          "Invalid server variable '${variable.name}'",
        )
        variable.allowedValues?.let { values ->
          builder.add(
            "if (!(%L as readonly unknown[]).includes(variable%L)) throw new globalThis.TypeError(%S);\n",
            literal(values),
            i,
            "Invalid server variable '${variable.name}'",
          )
        }
      }
      builder.add("endpoint = %T.serverUrl(%S, {", clientSettingsType, plan.server.url)
      plan.variables.forEachIndexed { i, variable ->
        builder.add(
          "%L: globalThis.String(variable%L),",
          objectPropertyKey(variable.serializationName ?: variable.name),
          i,
        )
      }
      builder.add(
        "}, %L);\n",
        if (plan.requiresDocumentBaseUri) {
          CodeBlock.of("values.documentBaseURL")
        } else {
          plan.documentBaseUri?.let { CodeBlock.of("%S", it) }
            ?: CodeBlock.of("undefined")
        },
      )
      builder.add(
        "defaultProfile = %L;\nbreak;\n%<}\n",
        (plan.server.securityProfile ?: options.profile)?.let { CodeBlock.of("%S", it) } ?: CodeBlock.of("undefined"),
      )
    }
    builder.add("default: throw new globalThis.TypeError('Unknown server configuration');\n%<}\n")
    builder.add(
      "const profile = options?.securityProfile === undefined ? defaultProfile : options.securityProfile ?? undefined;\n",
    )
    builder.add(
      "let alternatives: {readonly [operation: string]: readonly (readonly %T[])[]};\n",
      TypeName.namedImport("SecurityBinding", "@outfoxx/sunday"),
    )
    builder.add("switch (config.serverId ?? %S) {%>\n", plans.first().discriminator)
    plans.forEach { plan ->
      builder.add("case %S: {%>\n", plan.discriminator)
      builder.add("switch (profile) {%>\n")
      profiles.associateWith { api.clientFactorySecurity(services, it, plan.server) }.forEach { (profile, operations) ->
        builder.add("case %L: alternatives = {", profile?.let { CodeBlock.of("%S", it) } ?: CodeBlock.of("undefined"))
        operations.forEach { (id, alternatives) ->
          builder.add(
            "%L: [%L],",
            objectPropertyKey(id),
            alternatives.map { it.typeScriptBindings(profile) }.joinToCode(", "),
          )
        }
        builder.add("}; break;\n")
      }
      builder.add("default: throw new globalThis.TypeError('Unknown client security profile');\n%<}\n")
      builder.add("break;\n%<}\n")
    }
    builder.add("default: throw new globalThis.TypeError('Unknown server configuration');\n%<}\n")
    builder.add(
      "const credentials: {[scheme: string]: %T} = globalThis.Object.create(null);\n",
      TypeName.namedImport("Credentials", "@outfoxx/sunday"),
    )
    schemes.forEach { scheme ->
      builder.add(
        "if (globalThis.Object.hasOwn(options?.credentials ?? {}, %S) && options?.credentials?.[%S]) credentials[%S] = options.credentials[%S];\n",
        scheme.name,
        scheme.name,
        scheme.name,
        scheme.name,
      )
    }
    builder.add(
      "const requirements: {readonly [alternative in %L]: {readonly [scheme: string]: readonly string[]}} = {\n",
      alternativeName,
    )
    alternatives.forEach { choice ->
      builder.add("[%L.%L]: %L,\n", alternativeName, choice.name, literal(choice.requirement.permissions))
    }
    builder.add("};\n")
    builder.add(
      "if (globalThis.Object.keys(options?.securitySelection ?? {}).some(operation => !globalThis.Object.hasOwn(alternatives, operation))) throw new globalThis.TypeError('Unknown operation in security selection');\n",
    )
    builder.add(
      "const selectedAlternatives = globalThis.Object.fromEntries(globalThis.Object.entries(alternatives).map(([operation, choices]) => {\n%>const selection = options?.securitySelection && globalThis.Object.hasOwn(options.securitySelection, operation) ? options.securitySelection[operation] : undefined;\nif (selection === undefined) return [operation, choices];\nconst required = requirements[selection];\nreturn [operation, choices.filter(choice => choice.length === globalThis.Object.keys(required).length && choice.every(binding => required[binding.scheme]?.length === binding.scopes.length && binding.scopes.every(scope => required[binding.scheme].includes(scope))))];\n%<}));\n",
    )
    builder.add(
      "const settings = %T.resolve(endpoint, selectedAlternatives, credentials);\n",
      clientSettingsType,
    )
    builder.add(
      "const transport = factoryOrOptions(settings);\nreturn new %T(transport, options, settings);\n%<}\n",
      serviceClassName,
    )
    return builder.build()
  }

  private fun generateServiceType(
    serviceTypeName: TypeName.Standard,
    service: GeneratedService,
  ): TypeScriptServiceType {
    return typeRegistry.outputOwnership.within(service.outputOrigin(api)) {
      val mediaSelection = service.defaultMediaSelection(defaultMediaTypes)
      val interfaceBuilder =
        InterfaceSpec
          .builder(serviceTypeName.simpleName())
          .addTypeVariable(transportTypeVariable)
      val serviceClassName = TypeName.standard("${serviceTypeName.simpleName()}Client")
      val serviceClassBuilder =
        ClassSpec
          .builder(serviceClassName)
          .addTypeVariable(transportTypeVariable)
          .tag(CodeBlock.builder())

      serviceClassBuilder
        .addProperty(
          PropertySpec
            .builder("transport", transportTypeVariable, false, Modifier.PUBLIC)
            .initializer("transport")
            .build(),
        ).addProperty(
          PropertySpec
            .builder("defaultContentTypes", parameterizedType(ARRAY, MEDIA_TYPE))
            .build(),
        ).addProperty(
          PropertySpec
            .builder("defaultAcceptTypes", parameterizedType(ARRAY, MEDIA_TYPE))
            .build(),
        )

      val constructorBuilder =
        FunctionSpec
          .constructorBuilder()
          .addParameter("transport", transportTypeVariable, false, Modifier.PUBLIC)
          .addParameter(
            ParameterSpec
              .builder("options", serviceOptionsType().undefinable)
              .defaultValue("undefined")
              .build(),
          ).addStatement(
            "this.defaultContentTypes =\noptions?.defaultContentTypes ?? %L",
            mediaTypesArray(mediaSelection.contentTypes),
          ).addStatement(
            "this.defaultAcceptTypes =\noptions?.defaultAcceptTypes ?? %L",
            mediaTypesArray(mediaSelection.acceptTypes),
          )

      service.referencedProblems(index).forEach { problem ->
        constructorBuilder.addCode(
          CodeBlock
            .builder()
            .add("transport.registerProblem(%S, ", problem.resolvedTypeUri(options.defaultProblemBaseUri))
            .add(typeRegistry.schemaInitializer(problem.typeName()))
            .add(");\n")
            .build(),
        )
      }

      service.referencedSchemaProblems(index).forEach { (uri, model) ->
        constructorBuilder.addCode(
          CodeBlock
            .builder()
            .add("transport.registerProblem(%S, ", uri)
            .add(typeRegistry.schemaInitializer(model.typeName(model.name.toUpperCamelCase())))
            .add(");\n")
            .build(),
        )
      }

      if (options.generateClientConfig) {
        constructorBuilder.addParameter(
          ParameterSpec
            .builder(
              "clientSettings",
              clientSettingsType.undefinable,
              false,
              Modifier.PRIVATE,
            ).defaultValue("undefined")
            .build(),
        )
      }
      serviceClassBuilder.constructor(constructorBuilder.build())

      generateLocalModelTypes(serviceTypeName, service)

      service.operations.forEach { operation ->
        interfaceBuilder.addFunction(
          operation
            .operationFunctionSignature(serviceTypeName, defaultOptionalParameters = false)
            .toBuilder()
            .addModifiers(Modifier.ABSTRACT)
            .build(),
        )
        serviceClassBuilder.addFunction(operation.operationFunction(serviceTypeName, serviceClassBuilder))
      }

      return TypeScriptServiceType(
        interfaceBuilder,
        listOfNotNull(
          transportAliasCode(),
          serviceClassBuilder.extraCode(),
          serviceClassBuilder.build(),
          service.configurationFactory(serviceTypeName, serviceClassName)
            ?: service.factoryFunction(serviceTypeName, serviceClassName, mediaSelection),
          service.baseUrlNamespace(serviceTypeName),
        ),
      )
    }
  }

  private fun GeneratedService.baseUrlFunction(
    serviceTypeName: TypeName.Standard,
    static: Boolean = false,
    export: Boolean = false,
  ): FunctionSpec? {
    val baseUri = baseUri ?: return null
    val functionBuilder = FunctionSpec.builder("baseURL")

    if (export) {
      functionBuilder.addModifiers(Modifier.EXPORT)
    }
    if (static) {
      functionBuilder.addModifiers(Modifier.STATIC)
    }

    return functionBuilder
      .returns(URL_TEMPLATE)
      .apply {
        baseUriParameters.forEach { parameter ->
          addParameter(
            ParameterSpec
              .builder(parameter.name, parameter.type.typeName(serviceTypeName).optionalParameterType(parameter))
              .apply {
                parameter.defaultValue?.let { defaultValue(parameter.defaultValueCode(serviceTypeName, it)) }
              }.build(),
          )
        }
      }.addCode("return new URLTemplate(%>\n")
      .addCode("%S,\n{", baseUri)
      .apply {
        baseUriParameters.forEachIndexed { idx, parameter ->
          addCode("%N", parameter.name)

          if (idx < baseUriParameters.size - 1) {
            addCode(", ")
          }
        }
      }.addCode("}%<\n);\n")
      .build()
  }

  private fun GeneratedService.baseUrlNamespace(serviceTypeName: TypeName.Standard): ModuleSpec? {
    val baseUrlFunction = baseUrlFunction(serviceTypeName, export = true) ?: return null
    return ModuleSpec
      .builder(serviceTypeName.simpleName(), ModuleSpec.Kind.NAMESPACE)
      .addModifier(Modifier.EXPORT)
      .addFunction(baseUrlFunction)
      .build()
  }

  private fun GeneratedService.factoryFunction(
    serviceTypeName: TypeName.Standard,
    serviceClassName: TypeName.Standard,
    mediaSelection: GeneratedMediaSelection,
  ): FunctionSpec =
    FunctionSpec
      .builder(serviceTypeName.factoryFunctionName)
      .addModifiers(Modifier.EXPORT)
      .addTypeVariable(transportTypeVariable)
      .addParameter("transport", transportTypeVariable)
      .addParameter(
        ParameterSpec
          .builder("options", serviceOptionsType().undefinable)
          .defaultValue("undefined")
          .build(),
      ).returns(serviceTypeName.parameterized(transportTypeVariable))
      .addStatement("return new %T(transport, options)", serviceClassName)
      .build()

  private fun GeneratedParameter.defaultValueCode(
    serviceTypeName: TypeName.Standard,
    value: Any,
  ): CodeBlock = type.defaultValueCode(serviceTypeName, value)

  private fun GeneratedTypeRef.defaultValueCode(
    serviceTypeName: TypeName.Standard,
    value: Any?,
  ): CodeBlock {
    if (value == null) return literal(null)
    val model = modelOrNull(index)
    val resolved = model?.aliasedTypeRef() ?: this
    if (resolved != this) return resolved.defaultValueCode(serviceTypeName, value)
    if (value is List<*> && kind == GeneratedTypeRef.Kind.ARRAY) {
      val elements = value.map { arguments.firstOrNull()?.defaultValueCode(serviceTypeName, it) ?: literal(it) }
      val array = elements.joinToCode(", ", "[", "]")
      return if (collection == GeneratedCollectionKind.SET) CodeBlock.of("new %T(%L)", SET, array) else array
    }
    if (value is Map<*, *> && kind == GeneratedTypeRef.Kind.MAP) {
      return value.entries
        .map { (key, entryValue) ->
          CodeBlock.of(
            "[%S]: %L",
            key.toString(),
            arguments.firstOrNull()?.defaultValueCode(serviceTypeName, entryValue) ?: literal(entryValue),
          )
        }.joinToCode(", ", "{", "}")
    }
    val typeName = typeName(serviceTypeName).nonOptional
    if (typeName == URL_TYPE) {
      return CodeBlock.of("new %T(%L)", URL_TYPE, literal(value))
    }
    if (typeName in setOf(LOCAL_DATE, LOCAL_TIME, LOCAL_DATETIME, OFFSET_DATETIME)) {
      return CodeBlock.of("%T.parse(%L)", typeName, literal(value))
    }
    if (model != null && nominalTypes.branches(model).isNotEmpty()) {
      return CodeBlock.of("%L.parse(%L)", typeRegistry.schemaInitializer(typeName), literal(value))
    }
    if (model?.nominal == true) {
      return CodeBlock.of("%T(%L)", typeName, literal(value))
    }
    val enumModel = model?.takeIf { model -> model.kind == GeneratedModel.Kind.ENUM }
    if (value is String && enumModel != null) {
      val memberName = enumModel.requireTypeScriptEnumMemberNameForValue(value, "default")
      if (enumModel.unknownValue == value) {
        return CodeBlock.of("%T.%L(%S)", typeName, memberName, value)
      }
      return CodeBlock.of(
        "%T.%L",
        typeName,
        memberName,
      )
    }
    if (model?.kind in setOf(GeneratedModel.Kind.OBJECT, GeneratedModel.Kind.UNION)) {
      // Defaults contain wire values; the model schema owns nested codecs and constraints.
      return CodeBlock.of(
        "%Q({format: 'json', dateEncoding: %T.ISO8601, " +
          "numericDateDecoding: %T.MILLISECONDS_SINCE_EPOCH, " +
          "arrayBufferEncoding: %T.BASE64}).resolveSchema(%L).parse(%L)",
        SymbolSpec.importsName("createSchemaRuntime", "@outfoxx/sunday"),
        TypeName.namedImport("DateEncoding", "@outfoxx/sunday"),
        TypeName.namedImport("NumericDateDecoding", "@outfoxx/sunday"),
        TypeName.namedImport("ArrayBufferEncoding", "@outfoxx/sunday"),
        schemaInitializer(serviceTypeName, typeName),
        literal(value),
      )
    }
    return literal(value)
  }

  private fun GeneratedService.typeSimpleName(): String {
    val defaultUngroupedName =
      api.name
        .removeSuffix(" API")
        .split(Regex("\\s+"))
        .joinToString("") { it.toUpperCamelCase() } + "Service"
    val servicePrefix =
      when {
        group != null -> group
        name == defaultUngroupedName -> ""
        name.endsWith("Service") -> name.removeSuffix("Service")
        else -> name
      }

    return "${servicePrefix.toUpperCamelCase()}${options.serviceSuffix}"
  }

  private fun aggregateServiceTypeName(): TypeName.Standard {
    val serviceName = (options.aggregateServiceName ?: options.serviceSuffix).ifBlank { "API" }
    return typeRegistry.generatedTypeName(serviceName, serviceName.camelCaseToKebabCase())
  }

  private fun generateAggregateServiceType(
    aggregateTypeName: TypeName.Standard,
    services: List<GeneratedTypeScriptService>,
  ): TypeScriptServiceType {
    val mediaSelection = services.aggregateMediaSelection()
    val names = NameAllocator()
    val serviceProperties =
      services.map { service ->
        val proposedName = service.service.aggregatePropertyName()
        AggregateServiceProperty(service.typeName, names.newName(proposedName, service))
      }

    val constructorBuilder =
      FunctionSpec
        .constructorBuilder()
        .addParameter("transport", transportTypeVariable, false, Modifier.PUBLIC)
        .addParameter(
          ParameterSpec
            .builder("options", serviceOptionsType().undefinable)
            .defaultValue("undefined")
            .build(),
        ).addStatement(
          "this.defaultContentTypes =\noptions?.defaultContentTypes ?? %L",
          mediaTypesArray(mediaSelection.contentTypes),
        ).addStatement(
          "this.defaultAcceptTypes =\noptions?.defaultAcceptTypes ?? %L",
          mediaTypesArray(mediaSelection.acceptTypes),
        )

    if (options.generateClientConfig) {
      constructorBuilder.addParameter(
        ParameterSpec.builder("clientSettings", clientSettingsType.undefinable).defaultValue("undefined").build(),
      )
    }

    val aggregateInterfaceBuilder =
      InterfaceSpec
        .builder(aggregateTypeName.simpleName())
        .addTypeVariable(transportTypeVariable)
    val aggregateClassName = TypeName.standard("${aggregateTypeName.simpleName()}Client")
    val aggregateBuilder =
      ClassSpec
        .builder(aggregateClassName)
        .addTypeVariable(transportTypeVariable)
        .tag(CodeBlock.builder())
        .addProperty(
          PropertySpec
            .builder("defaultContentTypes", parameterizedType(ARRAY, MEDIA_TYPE))
            .build(),
        ).addProperty(
          PropertySpec
            .builder("defaultAcceptTypes", parameterizedType(ARRAY, MEDIA_TYPE))
            .build(),
        )

    serviceProperties.forEach { serviceProperty ->
      aggregateInterfaceBuilder.addProperty(
        PropertySpec
          .builder(serviceProperty.name, serviceProperty.typeName.parameterized(transportTypeVariable))
          .build(),
      )
      aggregateBuilder.addProperty(
        PropertySpec
          .builder(serviceProperty.name, serviceProperty.typeName.parameterized(transportTypeVariable))
          .build(),
      )
      constructorBuilder.addStatement(
        "this.%N = %T(transport, { defaultContentTypes: this.defaultContentTypes, " +
          "defaultAcceptTypes: this.defaultAcceptTypes }" +
          (if (clientConfigurations.isNotEmpty()) ", clientSettings" else "") + ")",
        serviceProperty.name,
        serviceProperty.typeName.factoryFunctionTypeName(),
      )
    }

    return TypeScriptServiceType(
      aggregateInterfaceBuilder,
      listOf(
        transportAliasCode(),
        aggregateBuilder.constructor(constructorBuilder.build()).build(),
        services.first().service.configurationFactory(
          aggregateTypeName,
          aggregateClassName,
          services.map { it.service },
        )
          ?: aggregateFactoryFunction(aggregateTypeName, aggregateClassName),
      ),
    )
  }

  private fun aggregateFactoryFunction(
    aggregateTypeName: TypeName.Standard,
    aggregateClassName: TypeName.Standard,
  ): FunctionSpec =
    FunctionSpec
      .builder(aggregateTypeName.factoryFunctionName)
      .addModifiers(Modifier.EXPORT)
      .addTypeVariable(transportTypeVariable)
      .addParameter("transport", transportTypeVariable)
      .addParameter(
        ParameterSpec
          .builder("options", serviceOptionsType().undefinable)
          .defaultValue("undefined")
          .build(),
      ).returns(aggregateTypeName.parameterized(transportTypeVariable))
      .addStatement("return new %T(transport, options)", aggregateClassName)
      .build()

  private fun GeneratedService.aggregatePropertyName(): String =
    typeSimpleName()
      .removeSuffix(options.serviceSuffix)
      .ifBlank { name.removeSuffix("Service") }
      .toLowerCamelCase()
      .typeScriptIdentifierName

  private fun transportAliasCode(): CodeBlock =
    CodeBlock.of(
      "type SundayTransport = %T<unknown>;\n",
      TRANSPORT,
    )

  private fun ClassSpec.Builder.extraCode(): CodeBlock? =
    (tags[CodeBlock.Builder::class] as? CodeBlock.Builder)
      ?.takeIf { it.isNotEmpty() }
      ?.build()

  private fun serviceOptionsType(): TypeName =
    TypeName.anonymousType(
      listOf(
        TypeName.Anonymous.Member("defaultContentTypes", parameterizedType(ARRAY, MEDIA_TYPE), true),
        TypeName.Anonymous.Member("defaultAcceptTypes", parameterizedType(ARRAY, MEDIA_TYPE), true),
      ),
    )

  private val TypeName.Standard.factoryFunctionName: String
    get() = "create${simpleName()}"

  private fun TypeName.Standard.factoryFunctionTypeName(): TypeName.Standard =
    TypeName.namedImport(factoryFunctionName, (base as SymbolSpec.Imported).source)

  private fun List<GeneratedTypeScriptService>.aggregateMediaSelection(): GeneratedMediaSelection {
    val contentTypes = linkedSetOf<String>()
    val acceptTypes = linkedSetOf<String>()

    forEach { service ->
      val mediaSelection = service.service.defaultMediaSelection(defaultMediaTypes)
      contentTypes.addAll(mediaSelection.contentTypes)
      acceptTypes.addAll(mediaSelection.acceptTypes)
    }

    return GeneratedMediaSelection(
      defaultMediaTypes.filter(contentTypes::contains),
      defaultMediaTypes.filter(acceptTypes::contains),
    )
  }

  private data class GeneratedTypeScriptService(
    val service: GeneratedService,
    val typeName: TypeName.Standard,
  )

  private data class TypeScriptServiceType(
    val interfaceBuilder: InterfaceSpec.Builder,
    val extras: List<Any>,
  )

  private data class AggregateServiceProperty(
    val typeName: TypeName.Standard,
    val name: String,
  )

  private fun generateLocalModelTypes(
    serviceTypeName: TypeName.Standard,
    service: GeneratedService,
  ) {
    index
      .referencedScopedModels(service)
      .forEach { model ->
        typeRegistry.outputOwnership.bind(serviceTypeName.nested(model.name), service.outputOrigin(api))
        when (model.kind) {
          GeneratedModel.Kind.ENUM -> generateLocalEnumModelType(serviceTypeName, model)
          GeneratedModel.Kind.OBJECT -> generateLocalObjectModelType(serviceTypeName, model)
          else -> Unit
        }
      }
  }

  private fun generateLocalEnumModelType(
    serviceTypeName: TypeName.Standard,
    model: GeneratedModel,
  ) {
    val typeName = serviceTypeName.nested(model.name)
    generateEnumModelType(typeName, model)
  }

  private fun generateProblemType(problem: GeneratedProblem) =
    typeRegistry.outputOwnership.within(problem.outputOrigin(api)) {
      val typeName = problem.typeName()
      val specName = typeName.sibling("Spec")
      val properties =
        problem.fields.map { field ->
          field to field.type.typeName(typeName).modelPropertyType(field)
        }
      val classBuilder =
        ClassSpec
          .builder(typeName)
          .addModifiers(Modifier.EXPORT)
          .superClass(PROBLEM)
          .addProperty(
            PropertySpec
              .builder("TYPE", STRING)
              .addModifiers(Modifier.STATIC)
              .initializer("%S", problem.typeUri)
              .build(),
          )

      properties.forEach { (field, fieldType) ->
        classBuilder.addProperty(
          PropertySpec
            .builder(field.name.typeScriptIdentifierName, fieldType)
            .build(),
        )
      }

      val constructorBuilder =
        FunctionSpec
          .constructorBuilder()
          .addParameter(
            ParameterSpec
              .builder("spec", specName)
              .apply {
                if (properties.isEmpty()) {
                  defaultValue("{}")
                }
              }.build(),
          ).addCode(problemSuperCode(problem, typeName, properties.map { it.first }))

      properties.forEach { (field, _) ->
        val fieldName = field.name.typeScriptIdentifierName
        constructorBuilder.addStatement("this.%N = spec.%N", fieldName, fieldName)
      }
      constructorBuilder.addStatement(
        "if (new.target === %T) %Q(this, %N, %T)",
        typeName,
        VALIDATE_MODEL_CONSTRUCTION,
        typeName.simpleName() + "Schema",
        typeName,
      )
      classBuilder.constructor(constructorBuilder.build())

      typeRegistry.addModelType(
        typeName,
        classBuilder,
        listOf(
          problemSpecSchemaCode(typeName, properties),
          problemSpecType(specName, typeName),
          problemSchemaCode(problem, typeName, properties),
        ),
      )
    }

  private fun problemSpecType(
    specName: TypeName.Standard,
    typeName: TypeName.Standard,
  ): TypeAliasSpec =
    TypeAliasSpec
      .builder(
        specName.simpleName(),
        schemaOutputTypeOf(typeName.sibling("SpecSchema")),
      ).addModifiers(Modifier.EXPORT)
      .build()

  private fun problemSpecSchemaCode(
    typeName: TypeName.Standard,
    properties: List<Pair<GeneratedModelProperty, TypeName>>,
  ): CodeBlock =
    CodeBlock
      .builder()
      .add(
        "export const %L = %Q((runtime: %T) => {\n",
        typeName.sibling("SpecSchema").simpleName(),
        DEFINE_MODEL_SCHEMA,
        SCHEMA_RUNTIME,
      ).add("  return %T.looseObject({\n", Z)
      .apply {
        properties.forEach { (field, _) ->
          add("    %S: ", field.name.typeScriptIdentifierName)
          add(field.type.zodSchema(typeName, field.required, field.validation))
          add(",\n")
        }
      }.add("    'title': %T.string().optional(),\n", Z)
      .add("    'status': %T.number().int().optional(),\n", Z)
      .add("    'detail': %T.string().optional(),\n", Z)
      .add(
        "    'instance': %T.union([%T.string(), %T.instanceof(%T)]).optional()\n",
        Z,
        Z,
        Z,
        URL_TYPE,
      ).add("  });\n")
      .add("});\n")
      .build()

  private fun problemSuperCode(
    problem: GeneratedProblem,
    typeName: TypeName.Standard,
    fields: List<GeneratedModelProperty>,
  ): CodeBlock =
    CodeBlock
      .builder()
      .add(
        """
        |super({
        |  ...spec,
        |  type: %T.TYPE,
        |  title: spec.title ?? %L,
        |  status: spec.status ?? %L,
        |  detail: spec.detail ?? %L,
        |  instance: spec.instance
        """.trimMargin(),
        typeName,
        problem.title?.let { CodeBlock.of("%S", it) } ?: CodeBlock.of("undefined"),
        problem.status?.let { CodeBlock.of("%L", it) } ?: CodeBlock.of("undefined"),
        problem.detail?.let { CodeBlock.of("%S", it) } ?: CodeBlock.of("undefined"),
      ).apply {
        if (fields.isNotEmpty()) {
          add(",\n")
          fields.forEachIndexed { idx, field ->
            val fieldName = field.name.typeScriptIdentifierName
            add("  %N: spec.%N", fieldName, fieldName)
            if (idx < fields.lastIndex) {
              add(",")
            }
            add("\n")
          }
        } else {
          add("\n")
        }
      }.add("});\n\n")
      .build()

  private fun problemSchemaCode(
    problem: GeneratedProblem,
    typeName: TypeName.Standard,
    properties: List<Pair<GeneratedModelProperty, TypeName>>,
  ): CodeBlock =
    CodeBlock
      .builder()
      .add(
        "export const %L = %Q((runtime: %T) => {\n",
        typeName.sibling("WireSchema").simpleName(),
        DEFINE_MODEL_SCHEMA,
        SCHEMA_RUNTIME,
      ).add("  return %T.extend({\n", PROBLEM_WIRE_SCHEMA)
      .add(
        "    'type': %Q(%T.literal(%S), true),\n",
        SymbolSpec.importsName("createProblemReferenceCodec", "@outfoxx/sunday"),
        Z,
        problem.typeUri,
      ).apply {
        val defaults = listOf("title" to problem.title, "status" to problem.status, "detail" to problem.detail)
        defaults.forEach { (name, value) ->
          add("    %S: %T.shape.%L", name, PROBLEM_WIRE_SCHEMA, name)
          if (value != null) {
            add(".pipe(%T.%L().prefault(", Z, if (name == "status") "number" else "string")
            if (value is String) add("%S", value) else add("%L", value)
            add("))")
          }
          add(",\n")
        }
        properties.forEach { (field, _) ->
          add("    %S: ", field.serializationName ?: field.name)
          add(field.type.zodSchema(typeName, field.required, field.validation))
          add(",\n")
        }
        add("  ")
      }.add("});\n")
      .add("});\n\n")
      .add(
        "export const %L: %T = %Q((runtime: %T) => {\n",
        typeName.sibling("Schema").simpleName(),
        SCHEMA_LIKE.parameterized(typeName),
        DEFINE_MODEL_SCHEMA,
        SCHEMA_RUNTIME,
      ).add(
        "  return %Q(%T, runtime.resolveSchema(%T));\n",
        CREATE_PROBLEM_CODEC,
        typeName,
        typeName.sibling("WireSchema"),
      ).add("});\n")
      .build()

  private fun generateSharedEnumModelType(model: GeneratedModel) =
    typeRegistry.outputOwnership.within(model.modelOutputOrigin()) {
      val simpleName = model.name.toUpperCamelCase()
      generateEnumModelType(model.typeName(simpleName), model)
    }

  private fun generateEnumModelType(
    typeName: TypeName.Standard,
    model: GeneratedModel,
  ) {
    if (model.unknownValue != null) {
      generateTolerantEnumModelType(typeName, model)
      return
    }

    val enumBuilder =
      EnumSpec
        .builder(typeName.simpleName())
        .addModifiers(Modifier.EXPORT)

    model.typeScriptEnumEntries().forEach { entry ->
      enumBuilder.addConstant(entry.name, CodeBlock.of("%S", entry.value))
    }

    val schemaCode =
      CodeBlock
        .builder()
        .add("export const %LSchema = ", typeName.simpleName())
        .add("%T.enum(%T)", Z, typeName)
        .add(";\n")
        .build()

    typeRegistry.addModelType(typeName, enumBuilder, listOf(schemaCode))
  }

  private fun generateTolerantEnumModelType(
    typeName: TypeName.Standard,
    model: GeneratedModel,
  ) {
    val entries = model.typeScriptEnumEntries()
    entries
      .groupBy { entry -> entry.value }
      .filterValues { duplicates -> duplicates.size > 1 }
      .forEach { (value, duplicates) ->
        genError(
          "TypeScript tolerant enum '${model.name}' wire value '$value' is used by multiple members " +
            duplicates.joinToString(", ") { entry -> "'${entry.name}'" } +
            ". Tolerant enums require unique wire values for raw-value interning.",
        )
      }
    val fallbackValue = requireNotNull(model.unknownValue)
    val fallbackEntry =
      entries.singleOrNull { entry -> entry.value == fallbackValue }
        ?: genError(
          "TypeScript tolerant enum '${model.name}' unknown value '$fallbackValue' does not match any enum value",
        )
    val knownEntries = entries.filterNot { entry -> entry == fallbackEntry }
    val kindTypeName = TypeName.standard(entries.joinToString(" | ") { entry -> "'${entry.name}'" })
    val instancesTypeName = TypeName.standard("Map<string, ${typeName.simpleName()}>")
    val classBuilder =
      ClassSpec
        .builder(typeName.simpleName())
        .addModifiers(Modifier.EXPORT)
        .addProperty(
          PropertySpec
            .builder("instances", instancesTypeName)
            .addModifiers(Modifier.PRIVATE, Modifier.STATIC)
            .initializer("new Map()")
            .build(),
        ).addProperty(
          PropertySpec
            .builder("kind", kindTypeName)
            .addModifiers(Modifier.READONLY)
            .build(),
        ).addProperty(
          PropertySpec
            .builder("rawValue", STRING)
            .addModifiers(Modifier.READONLY)
            .build(),
        ).constructor(
          FunctionSpec
            .constructorBuilder()
            .addModifiers(Modifier.PRIVATE)
            .addParameter("kind", kindTypeName)
            .addParameter("rawValue", STRING)
            .addStatement("this.kind = kind")
            .addStatement("this.rawValue = rawValue")
            .build(),
        ).addFunction(
          FunctionSpec
            .builder("toString")
            .returns(STRING)
            .addStatement("return this.rawValue")
            .build(),
        ).apply {
          knownEntries.forEach { entry ->
            addProperty(
              PropertySpec
                .builder(entry.name, typeName)
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .initializer("%T.intern(%S, %S)", typeName, entry.name, entry.value)
                .build(),
            )
          }
          addFunction(
            FunctionSpec
              .builder(fallbackEntry.name)
              .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
              .addParameter("rawValue", STRING)
              .returns(typeName)
              .addStatement("return %T.intern(%S, rawValue)", typeName, fallbackEntry.name)
              .build(),
          )
          addFunction(
            FunctionSpec
              .builder("fromValue")
              .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
              .addParameter("rawValue", STRING)
              .returns(typeName)
              .apply {
                beginControlFlow("switch (rawValue)")
                knownEntries.forEach { entry ->
                  addStatement("case %S: return %T.%L", entry.value, typeName, entry.name)
                }
                addStatement("default: return %T.%L(rawValue)", typeName, fallbackEntry.name)
                endControlFlow()
              }.build(),
          )
          addFunction(
            FunctionSpec
              .builder("intern")
              .addModifiers(Modifier.PRIVATE, Modifier.STATIC)
              .addParameter("kind", kindTypeName)
              .addParameter("rawValue", STRING)
              .returns(typeName)
              .addStatement("const key = kind.length + ':' + kind + rawValue")
              .addStatement("const existing = %T.instances.get(key)", typeName)
              .beginControlFlow("if (existing !== undefined)")
              .addStatement("return existing")
              .endControlFlow()
              .addStatement("const value = new %T(kind, rawValue)", typeName)
              .addStatement("%T.instances.set(key, value)", typeName)
              .addStatement("return value")
              .build(),
          )
        }
    val allowRequests =
      model.tolerance.allowsUnknown(
        options.generationContext(GenerationMode.Client, PayloadUse.Request),
      )
    val schemaCode =
      CodeBlock
        .builder()
        .add(
          "export const %LSchema = %Q((runtime: %T) => {\n",
          typeName.simpleName(),
          DEFINE_MODEL_SCHEMA,
          SCHEMA_RUNTIME,
        ).add("  const output = %T.custom<%T>((value) => value instanceof %T)\n", Z, typeName, typeName)
        .add(
          "    .refine((value) => %L || runtime.mode === 'response' || value.kind !== %S, ",
          allowRequests,
          fallbackEntry.name,
        ).add("{ message: 'Unknown enum value is not permitted in requests', params: { reason: 'unknown_enum' } });\n")
        .add("  return %T.codec(%T.string(), output, {\n", Z, Z)
        .add("    decode: (value) => %T.fromValue(value),\n", typeName)
        .add("    encode: (value) => value.rawValue,\n")
        .add("  });\n")
        .add("});\n")
        .build()

    typeRegistry.addModelType(typeName, classBuilder, listOf(schemaCode))
  }

  private fun generateSharedObjectModelType(model: GeneratedModel) =
    typeRegistry.outputOwnership.within(model.modelOutputOrigin()) {
      val simpleName = model.name.toUpperCamelCase()
      val typeName = model.typeName(simpleName)
      generateObjectModelType(typeName, model, typeName, typeName.sibling("Spec"))
    }

  private fun generateNominalModelType(model: GeneratedModel) =
    typeRegistry.outputOwnership.within(model.modelOutputOrigin()) {
      val name = model.typeName(model.name.toUpperCamelCase())
      val scalar = nominalTypes.scalar(model)
      val schema =
        CodeBlock
          .builder()
          .add(
            "/** Validating schema for %L. */\nexport const %LSchema = ",
            model.name,
            name.simpleName(),
          ).add(scalar.type.directZodSchema(true, scalar.property.validation)!!)
      if (scalar.type.name == "integer") {
        schema.add(".refine(Number.isInteger)")
      }
      scalar.patterns.filterNot { it == scalar.property.validation["pattern"] }.forEach {
        schema.add(".regex(new RegExp(%S))", it)
      }
      schema
        .add(".brand<%S>();\n", model.name)
        .add(
          "/** Validates and brands a raw scalar. */\nexport function %L(value: %T): %T {\n",
          name.simpleName(),
          scalar.type.typeName(name),
          name,
        ).add("  return %LSchema.parse(value);\n}\n", name.simpleName())
        .add(
          "/** Tests whether a value satisfies this scalar's schema. */\nexport function is%L(value: unknown): value is %T {\n",
          name.simpleName(),
          name,
        ).add("  return %LSchema.safeParse(value).success;\n}\n", name.simpleName())
      typeRegistry.addModelType(
        name,
        TypeAliasSpec.builder(name.simpleName(), schemaOutputType(name)).addModifiers(Modifier.EXPORT),
        listOf(schema.build()),
      )
    }

  private fun generateSharedUnionModelType(model: GeneratedModel) =
    typeRegistry.outputOwnership.within(model.modelOutputOrigin()) {
      val simpleName = model.name.toUpperCamelCase()
      val typeName = model.typeName(simpleName)
      val typeAliasBuilder =
        TypeAliasSpec
          .builder(
            typeName.simpleName(),
            if (model.isRecursiveModel()) {
              TypeName.unionType(*model.aliases.map { alias -> alias.typeName(typeName) }.toTypedArray())
            } else {
              schemaOutputType(typeName)
            },
          ).addModifiers(Modifier.EXPORT)

      typeRegistry.addModelType(
        typeName,
        typeAliasBuilder,
        listOf(
          unionSchemaCode(
            typeName,
            model,
            schemaTypeName = typeName.takeIf { model.isRecursiveModel() },
          ),
        ),
      )
    }

  private fun generateDiscriminatorFallbackType(model: GeneratedModel) {
    return typeRegistry.outputOwnership.within(model.modelOutputOrigin()) {
      val fallback = discriminatorFallbacks[model] ?: return
      if (!generatedDiscriminatorFallbacks.add(model)) {
        return
      }
      val typeName = model.typeName(fallback.modelName.toUpperCamelCase())
      val exposedProperties =
        buildList {
          if (!fallback.externallyDiscriminated) {
            add(fallback.discriminatorProperty)
          }
          addAll(fallback.baseProperties)
        }
      val interfaceBuilder =
        InterfaceSpec
          .builder(typeName.simpleName())
          .addModifiers(Modifier.EXPORT)
          .addSuperInterface(TypeName.namedImport("UnknownVariant", "@outfoxx/sunday"))
          .apply {
            if (fallback.hierarchy.kind == GeneratedModel.Kind.OBJECT && fallback.hierarchy.isProblemModel()) {
              addSuperInterface(fallback.hierarchy.typeName(fallback.hierarchy.name.toUpperCamelCase()))
            }
          }
      exposedProperties.forEach { property ->
        val propertyType = property.type.typeName(typeName).modelPropertyType(property)
        interfaceBuilder.addProperty(
          PropertySpec
            .builder(property.name.typeScriptIdentifierName, propertyType.nonUndefinable)
            .optional(propertyType.isUndefinable)
            .build(),
        )
      }
      interfaceBuilder.addProperty(
        PropertySpec
          .builder("rawBody", TypeName.implicit("Readonly<Record<string, unknown>>"))
          .addModifiers(Modifier.READONLY)
          .build(),
      )

      typeRegistry.addModelType(
        typeName,
        interfaceBuilder,
        listOf(discriminatorFallbackSchemaCode(typeName, fallback, exposedProperties)),
      )
    }
  }

  private fun discriminatorFallbackSchemaCode(
    typeName: TypeName.Standard,
    fallback: GeneratedDiscriminatorFallback,
    exposedProperties: List<GeneratedModelProperty>,
  ): CodeBlock {
    val mappedValues = fallback.mappedValuesCode()
    val allowRequests =
      (fallback.hierarchy.tolerance ?: fallback.enumModel?.tolerance)
        .allowsUnknown(options.generationContext(GenerationMode.Client, PayloadUse.Request))
    return CodeBlock
      .builder()
      .add(
        "export const %LSchema: %T = %Q((runtime: %T) => {\n",
        typeName.simpleName(),
        SCHEMA_LIKE.parameterized(typeName),
        DEFINE_MODEL_SCHEMA,
        SCHEMA_RUNTIME,
      ).add(
        "  const wireSchema = %T.%L({\n",
        Z,
        if (modelProperties.isClosed(fallback.hierarchy)) "strictObject" else "looseObject",
      ).apply {
        exposedProperties.forEach { property ->
          add("    %S: ", property.serializationName ?: property.name)
          if (property == fallback.discriminatorProperty && !fallback.externallyDiscriminated) {
            if (fallback.enumModel == null) {
              add(property.copy(required = true).zodSchema(typeName))
            } else {
              add("%T.string()", Z)
            }
            add(".refine((value) => ![%L].includes(value)),\n", mappedValues)
          } else {
            add(property.zodSchema(typeName))
            add(",\n")
          }
        }
      }.add("  });\n")
      .add(
        "  return %T.codec(%T.unknown(), %T.custom<%T>((value) => " +
          "%Q(value))" +
          ".refine(() => %L || runtime.mode === 'response', " +
          "{ message: 'Unknown union variant is not permitted in requests', params: { reason: 'unknown_union' } }), {\n",
        Z,
        Z,
        Z,
        typeName,
        SymbolSpec.importsName("isUnknownVariant", "@outfoxx/sunday"),
        allowRequests,
      ).add("    decode: (rawValue, context) => {\n")
      .add("      const result = wireSchema.safeParse(rawValue);\n")
      .add("      if (!result.success) {\n")
      .add("        context.issues.push(...result.error.issues.map((issue) => ({ ...issue, input: undefined })));\n")
      .add("        return %T.NEVER;\n", Z)
      .add("      }\n")
      .add("      const value = result.data;\n")
      .add("      return {\n")
      .add("        [%Q]: true as const,\n", SymbolSpec.importsName("UnknownVariantTag", "@outfoxx/sunday"))
      .apply {
        exposedProperties.forEach { property ->
          add("        %N: ", property.name.typeScriptIdentifierName)
          if (property == fallback.discriminatorProperty &&
            !fallback.externallyDiscriminated &&
            fallback.enumModel != null
          ) {
            add(
              "%T.fromValue(value[%S]),\n",
              property.type.typeName(typeName),
              property.serializationName ?: property.name,
            )
          } else {
            add("value[%S],\n", property.serializationName ?: property.name)
          }
        }
      }.add("        rawBody: rawValue as Readonly<Record<string, unknown>>,\n")
      .add("      };\n")
      .add("    },\n")
      .add("    encode: (value, context) => {\n")
      .add("      const result = wireSchema.safeParse(value.rawBody);\n")
      .add("      if (!result.success) {\n")
      .add("        context.issues.push(...result.error.issues.map((issue) => ({ ...issue, input: undefined })));\n")
      .add("        return %T.NEVER;\n", Z)
      .add("      }\n")
      .add("      return value.rawBody;\n")
      .add("    },\n")
      .add("  });\n")
      .add("});\n")
      .build()
  }

  private fun GeneratedModel.preservesExtensions(): Boolean =
    modelProperties.hasExtensionStorage(this, options.preserveUnknownFields) ||
      isProblemModel() &&
      inheritsExtensionStorage()

  private fun GeneratedModel.inheritsExtensionStorage(): Boolean =
    inherits.firstOrNull()?.modelOrNull(index)?.preservesExtensions() == true

  private fun generateObjectModelType(
    ownerTypeName: TypeName.Standard,
    model: GeneratedModel,
    typeName: TypeName.Standard,
    specName: TypeName.Standard,
  ) {
    if (!model.isProblemModel()) {
      generatePlainObjectModelType(ownerTypeName, model, typeName)
      return
    }

    val rootDiscriminatorName = model.rootModel()?.discriminator
    val inheritedProperties = model.inheritedProperties(rootDiscriminatorName)
    val declaredProperties = model.declaredProperties(inheritedProperties, rootDiscriminatorName)
    val allSerializableProperties = inheritedProperties.withoutOverridesFrom(declaredProperties) + declaredProperties
    val childModels = model.childModels()
    val isDiscriminatorBase = rootDiscriminatorName != null && childModels.isNotEmpty()
    val isProblemModel = model.isProblemModel()
    val leafDiscriminatorValue =
      rootDiscriminatorName
        ?.takeIf { model.inherits.isNotEmpty() && childModels.isEmpty() }
        ?.let { model.discriminatorValue ?: model.name }
    val discriminatorProperty =
      rootDiscriminatorName
        ?.let { discriminatorName ->
          (model.inheritedProperties(null) + model.properties)
            .firstOrNull { property -> property.name == discriminatorName }
        }
    val discriminatorTypeName = discriminatorProperty?.type?.typeName(ownerTypeName)
    val superTypeName = model.inherits.firstOrNull()?.typeName(ownerTypeName) as? TypeName.Standard
    val isRootProblemModel = isProblemModel && superTypeName == null
    val inheritedPropertyNames = inheritedProperties.map { property -> property.name }.toSet()

    val interfaceBuilder =
      InterfaceSpec
        .builder(specName.simpleName())
        .addModifiers(Modifier.EXPORT)
    val classBuilder =
      ClassSpec
        .builder(typeName.simpleName())
        .addModifiers(Modifier.EXPORT)
        .addMixin(specName)
        .tag(TypeScriptTypeRegistry.SpecificationInterface(interfaceBuilder))

    when {
      superTypeName != null -> {
        classBuilder.superClass(superTypeName)
        interfaceBuilder.addSuperInterface(superTypeName.sibling("Spec"))
      }

      isRootProblemModel -> {
        classBuilder.superClass(PROBLEM)
      }
    }

    if (isDiscriminatorBase) {
      classBuilder.addModifiers(Modifier.ABSTRACT)
      discriminatorProperty?.let { property ->
        classBuilder.addProperty(
          PropertySpec
            .builder(property.name.typeScriptIdentifierName, requireNotNull(discriminatorTypeName))
            .addModifiers(Modifier.ABSTRACT, Modifier.READONLY)
            .build(),
        )
      }
    }

    declaredProperties.forEach { property ->
      val propertyName = property.name.typeScriptIdentifierName
      // Inherited problem properties retain their runtime types; wire schemas still enforce constants.
      val propertyType =
        (
          if (isProblemModel && (property.serializationName ?: property.name) in setOf("type", "instance")) {
            TypeName.unionType(URL_TYPE, TypeName.STRING)
          } else {
            property.type.typeName(ownerTypeName)
          }
        ).modelPropertyType(
          if (isProblemModel) property.copy(allowedValues = null) else property,
        )
      interfaceBuilder.addProperty(
        PropertySpec
          .builder(propertyName, propertyType.nonUndefinable)
          .optional(propertyType.isUndefinable)
          .apply { if (property.allowedValues?.size == 1) addModifiers(Modifier.READONLY) }
          .build(),
      )
      if (
        !(isRootProblemModel && property.isSatisfiedByBaseProblemClass()) &&
        !(isProblemModel && superTypeName != null && property.name in inheritedPropertyNames)
      ) {
        classBuilder.addProperty(
          PropertySpec
            .builder(propertyName, propertyType.nonUndefinable)
            .optional(propertyType.isUndefinable)
            .apply { if (property.allowedValues?.size == 1) addModifiers(Modifier.READONLY) }
            .build(),
        )
      }
    }

    if (leafDiscriminatorValue != null && discriminatorProperty != null && discriminatorTypeName != null) {
      classBuilder.addFunction(
        FunctionSpec
          .builder(discriminatorProperty.name.typeScriptIdentifierName)
          .addModifiers(Modifier.GET)
          .returns(discriminatorTypeName)
          .addStatement(
            "return %L",
            discriminatorValueCode(
              discriminatorProperty,
              discriminatorTypeName,
              leafDiscriminatorValue,
            ),
          ).build(),
      )
    }

    if (model.preservesExtensions() && !model.inheritsExtensionStorage()) {
      val extensionType = TypeName.implicit("{readonly [key: string]: unknown}")
      interfaceBuilder.addProperty(PropertySpec.builder(extensionFieldName, extensionType).optional(true).build())
      classBuilder.addProperty(
        PropertySpec
          .builder(extensionFieldName, extensionType)
          .addModifiers(Modifier.READONLY)
          .addTSDoc("Schema-permitted dynamic fields, serialized at their original JSON level.")
          .build(),
      )
    }

    if (allSerializableProperties.isNotEmpty() || model.preservesExtensions()) {
      val constants = allSerializableProperties.filter { it.allowedValues?.size == 1 }
      val defaulted = allSerializableProperties.filter { it.defaultValue != null && it !in constants }
      val initialized = constants + defaulted
      val constructorType =
        if (initialized.isEmpty()) {
          specName
        } else {
          val keys = initialized.joinToString(" | ") { literal(it.name.typeScriptIdentifierName).toString() }
          TypeName.implicit(
            CodeBlock.of("Omit<%T, %L> & Partial<Pick<%T, %L>>", specName, keys, specName, keys).toString(),
          )
        }
      val constructorBuilder =
        FunctionSpec
          .constructorBuilder()
          .addParameter(
            ParameterSpec
              .builder("init", constructorType)
              .apply {
                if (allSerializableProperties.all { !it.required || it in initialized }) defaultValue("{}")
              }.build(),
          )

      val inputName = if (initialized.isEmpty()) "init" else "values"
      if (initialized.isNotEmpty()) {
        constructorBuilder.addStatement(
          "const values: %T = {...init, %L}",
          specName,
          initialized
            .map {
              val value = if (it in constants) it.allowedValues!!.single() else modelProperties.scalarDefault(it)
              CodeBlock.of(
                "%N: init.%N === undefined ? %L : init.%N",
                it.name.typeScriptIdentifierName,
                it.name.typeScriptIdentifierName,
                it.type.defaultValueCode(ownerTypeName, value),
                it.name.typeScriptIdentifierName,
              )
            }.joinToCode(", "),
        )
      }
      if (superTypeName != null) {
        if (inheritedProperties.isNotEmpty() || model.inheritsExtensionStorage()) {
          constructorBuilder.addStatement("super(%N)", inputName)
        } else {
          constructorBuilder.addStatement("super()")
        }
      } else if (isRootProblemModel) {
        constructorBuilder.addCode(model.problemModelSuperCode(inputName))
      }

      declaredProperties.forEach { property ->
        val propertyName = property.name.typeScriptIdentifierName
        if (
          !(isRootProblemModel && property.isSatisfiedByBaseProblemClass()) &&
          !(isProblemModel && superTypeName != null && property.name in inheritedPropertyNames)
        ) {
          constructorBuilder.addStatement("this.%N = %N.%N", propertyName, inputName, propertyName)
        }
      }
      if (model.preservesExtensions()) {
        if (!model.inheritsExtensionStorage()) {
          constructorBuilder.addStatement(
            "this.%N = Object.freeze({...init.%N})",
            extensionFieldName,
            extensionFieldName,
          )
        }
      }
      if (!isDiscriminatorBase) {
        constructorBuilder.addCode(
          CodeBlock
            .builder()
            .add("if (new.target === %T) {\n", typeName)
            .indent()
            .add("%Q(this, ", VALIDATE_MODEL_CONSTRUCTION)
            .add(typeRegistry.schemaInitializer(typeName))
            .add(", %T);\n", typeName)
            .apply {
              // Lock after the complete descendant has initialized and validated its effective constants.
              constants.forEach { property ->
                addStatement(
                  "Object.defineProperty(this, %S, {enumerable: true, configurable: false, get: () => %L})",
                  property.name.typeScriptIdentifierName,
                  property.type.defaultValueCode(ownerTypeName, property.allowedValues!!.single()),
                )
              }
            }.unindent()
            .add("}\n")
            .build(),
        )
      }
      classBuilder.constructor(constructorBuilder.build())

      if (!isDiscriminatorBase) {
        classBuilder.addFunction(
          FunctionSpec
            .builder("copy")
            .returns(typeName)
            .addParameter("changes", PARTIAL.parameterized(specName))
            .addStatement("return new %T(Object.assign({}, this, changes))", typeName)
            .build(),
        )
      }
    }

    val toStringValues =
      allSerializableProperties.joinToString(", ") { property ->
        val propertyName = property.name.typeScriptIdentifierName
        "$propertyName='\${this.$propertyName}'"
      }
    val toStringTemplate =
      CodeBlock
        .of("%N(%L)", typeName, toStringValues)
        .toString()
    classBuilder.addFunction(
      FunctionSpec
        .builder("toString")
        .returns(STRING)
        .addStatement("return %P", toStringTemplate)
        .build(),
    )

    val schemaCode =
      if (isDiscriminatorBase) {
        if (model.externallyDiscriminated) {
          externallyDiscriminatedObjectSchemaCode(typeName, allSerializableProperties, model)
        } else {
          discriminatedObjectSchemaCode(
            typeName,
            model,
            childModels,
            discriminatorFallbacks[model],
          )
        }
      } else {
        localObjectSchemaCode(
          ownerTypeName,
          typeName,
          allSerializableProperties,
          model = model,
          leafDiscriminator =
            leafDiscriminatorValue?.let { value ->
              requireNotNull(discriminatorProperty) to value
            },
        )
      }
    val typedExternalDiscriminatorCode = model.externalDiscriminatorTypedCode(typeName, allSerializableProperties)

    if (model.isInDiscriminatedHierarchy()) {
      typeRegistry.addModelType(typeName, classBuilder)
      typeRegistry.addCompanionSchemaCode(typeName, schemaCode)
    } else {
      typeRegistry.addModelType(typeName, classBuilder, listOfNotNull(typedExternalDiscriminatorCode, schemaCode))
    }
  }

  private fun generatePlainObjectModelType(
    ownerTypeName: TypeName.Standard,
    model: GeneratedModel,
    typeName: TypeName.Standard,
  ) {
    val rootDiscriminatorName = model.rootModel()?.discriminator
    val inheritedProperties = model.inheritedProperties(rootDiscriminatorName)
    val declaredProperties = model.declaredProperties(inheritedProperties, rootDiscriminatorName)
    val allSerializableProperties = inheritedProperties.withoutOverridesFrom(declaredProperties) + declaredProperties
    val discriminatorCases = model.discriminatorCaseModels()
    val isDiscriminatorBase = rootDiscriminatorName != null && discriminatorCases.isNotEmpty()
    val leafDiscriminatorValue =
      rootDiscriminatorName
        ?.takeIf { model.inherits.isNotEmpty() && discriminatorCases.isEmpty() }
        ?.let { model.discriminatorValue ?: model.name }
    val discriminatorProperty =
      rootDiscriminatorName
        ?.let { discriminatorName ->
          (model.inheritedProperties(null) + model.properties)
            .firstOrNull { property -> property.name == discriminatorName }
        }

    val recursiveModel = model.isRecursiveModel()
    val needsExplicitSchemaType =
      recursiveModel ||
        (isDiscriminatorBase && discriminatorCases.any { (_, caseModel) -> caseModel.isRecursiveModel() })
    val typeSpec: AnyTypeSpecBuilder =
      if (needsExplicitSchemaType && isDiscriminatorBase) {
        TypeAliasSpec
          .builder(
            typeName.simpleName(),
            TypeName.unionType(
              *discriminatorCases
                .map { (_, caseModel) -> caseModel.typeName(caseModel.name.toUpperCamelCase()) }
                .distinct()
                .toTypedArray(),
            ),
          ).addModifiers(Modifier.EXPORT)
      } else if (needsExplicitSchemaType) {
        plainObjectInterfaceType(
          typeName,
          allSerializableProperties,
          leafDiscriminatorValue?.let { value ->
            requireNotNull(discriminatorProperty) to value
          },
        )
      } else {
        TypeAliasSpec
          .builder(typeName.simpleName(), schemaOutputType(typeName))
          .addModifiers(Modifier.EXPORT)
      }

    val schemaCode =
      if (isDiscriminatorBase) {
        if (model.externallyDiscriminated) {
          plainExternallyDiscriminatedObjectSchemaCode(
            typeName,
            discriminatorCases.map { (_, caseModel) -> caseModel }.distinct(),
            typeName.takeIf { needsExplicitSchemaType },
          )
        } else {
          plainDiscriminatedObjectSchemaCode(
            typeName,
            model,
            requireNotNull(rootDiscriminatorName),
            discriminatorCases,
            discriminatorFallbacks[model],
            typeName.takeIf { needsExplicitSchemaType },
          )
        }
      } else {
        plainObjectSchemaCode(
          ownerTypeName,
          typeName,
          allSerializableProperties,
          model = model,
          schemaTypeName = typeName.takeIf { needsExplicitSchemaType },
          leafDiscriminator =
            leafDiscriminatorValue?.let { value ->
              requireNotNull(discriminatorProperty) to value
            },
        )
      }

    val patch = api.models.singleOrNull { it.patchOf?.let(index::modelOrNull) == model }
    val original = model.patchOf?.let(index::modelOrNull)
    val helpers =
      when {
        patch != null ->
          TypeScriptPatchHelpers.adapters(
            typeName,
            patch.typeName(patch.name.toUpperCamelCase()),
            patchSupportName(model),
            patch.properties.firstOrNull { it.patchDiscriminator }?.wireName,
          )
        original != null ->
          TypeScriptPatchHelpers.factory(
            typeName,
            original.typeName(original.name.toUpperCamelCase()),
            patchSupportName(model),
          )
        else -> null
      }
    typeRegistry.addModelType(typeName, typeSpec, listOfNotNull(schemaCode, helpers))
  }

  private fun schemaOutputType(typeName: TypeName.Standard): TypeName = schemaOutputTypeOf(typeName.sibling("Schema"))

  private fun schemaOutputTypeOf(schemaTypeName: TypeName.Standard): TypeName =
    SCHEMA_OUTPUT.parameterized(TypeName.standard("typeof ${schemaTypeName.simpleName()}"))

  private fun plainObjectInterfaceType(
    typeName: TypeName.Standard,
    properties: List<GeneratedModelProperty>,
    leafDiscriminator: Pair<GeneratedModelProperty, String>? = null,
  ): AnyTypeSpecBuilder {
    val interfaceBuilder =
      InterfaceSpec
        .builder(typeName.simpleName())
        .addModifiers(Modifier.EXPORT)

    leafDiscriminator?.let { (property, _) ->
      interfaceBuilder.addProperty(
        PropertySpec
          .builder(property.wireName.quotedIfNotTypeScriptIdentifier, property.type.typeName(typeName))
          .build(),
      )
    }

    properties.forEach { property ->
      val propertyType = property.type.typeName(typeName).modelPropertyType(property)
      interfaceBuilder.addProperty(
        PropertySpec
          .builder(property.wireName.quotedIfNotTypeScriptIdentifier, propertyType.nonUndefinable)
          .optional(propertyType.isUndefinable)
          .build(),
      )
    }

    return interfaceBuilder
  }

  private fun generateLocalObjectModelType(
    serviceTypeName: TypeName.Standard,
    model: GeneratedModel,
  ) {
    val typeName = serviceTypeName.nested(model.name)
    val specName = serviceTypeName.nested("${model.name}Spec")
    generateObjectModelType(serviceTypeName, model, typeName, specName)
  }

  private fun GeneratedModel.rootModel(): GeneratedModel? {
    val parent = inherits.firstOrNull()?.modelOrNull(index)
    return parent?.rootModel() ?: this
  }

  private fun GeneratedModel.childModels(): List<GeneratedModel> =
    api.models.filter { candidate ->
      candidate.inherits.any { inherited -> inherited.modelOrNull(index) == this }
    }

  private fun GeneratedModel.discriminatorCaseModels(): List<Pair<String?, GeneratedModel>> =
    buildList {
      val mappedModels =
        discriminatorMappings
          .mapNotNull { (discriminatorValue, typeRef) ->
            val model = typeRef.modelOrNull(index) ?: return@mapNotNull null
            discriminatorValue to model
          }
      val childModels = discriminatorChildren(index) { it.childModels() }
      childModels.forEach { childModel ->
        val childMappings = mappedModels.filter { (_, mappedModel) -> mappedModel == childModel }
        if (childMappings.isEmpty()) {
          add(childModel.discriminatorValue to childModel)
        } else {
          addAll(childMappings)
        }
      }
      addAll(mappedModels.filter { (_, mappedModel) -> mappedModel !in childModels })
    }

  private fun GeneratedModel.isRecursiveModel(): Boolean = referencesModel(this, mutableSetOf())

  private fun GeneratedModel.referencesModel(
    target: GeneratedModel,
    visited: MutableSet<GeneratedModel>,
  ): Boolean {
    if (!visited.add(this)) {
      return false
    }
    return referencedModels().any { referenced ->
      referenced == target || referenced.referencesModel(target, visited)
    }
  }

  private fun GeneratedModel.referencedModels(): List<GeneratedModel> =
    buildList {
      modelProperties.fields(this@referencedModels).forEach { field -> addAll(field.storage.type.referencedModels()) }
      aliases.forEach { alias -> addAll(alias.referencedModels()) }
      childModels().forEach { childModel -> add(childModel) }
      additionalProperties?.type?.let { additionalPropertiesType ->
        addAll(additionalPropertiesType.referencedModels())
      }
      patternProperties.forEach { patternProperty -> addAll(patternProperty.type.referencedModels()) }
    }.distinct()

  private fun GeneratedTypeRef.referencedModels(): List<GeneratedModel> =
    buildList {
      modelOrNull(index)?.let(::add)
      arguments.forEach { argument -> addAll(argument.referencedModels()) }
    }

  private fun GeneratedModel.isProblemModel(): Boolean =
    rootModel()?.let { root ->
      root.name.endsWith("Problem") &&
        root.properties.any { property -> property.name == "type" } &&
        root.properties.any { property -> property.name == "title" } &&
        root.properties.any { property -> property.name == "status" }
    } == true

  private fun GeneratedModelProperty.isSatisfiedByBaseProblemClass(): Boolean =
    serializationName == null &&
      (name in requiredBaseProblemProperties || (name in optionalBaseProblemProperties && !required))

  private fun GeneratedModel.problemModelSuperCode(inputName: String): CodeBlock =
    CodeBlock
      .builder()
      .add(
        """
        |super({
        |  ...$inputName,
        |  type: $inputName.type ?? %T.BLANK_URL,
        |  title: $inputName.title,
        |  status: $inputName.status,
        |  detail: %L,
        |  instance: %L
        |});
        |
        """.trimMargin(),
        PROBLEM,
        if (properties.any { it.name == "detail" }) "$inputName.detail ?? undefined" else "undefined",
        if (properties.any { it.name == "instance" }) "$inputName.instance ?? undefined" else "undefined",
      ).build()

  private fun GeneratedModel.inheritedProperties(discriminatorName: String?): List<GeneratedModelProperty> =
    modelProperties
      .fields(this)
      .filter { it.inherited }
      .map { it.effective }
      .filterNot { it.name == discriminatorName }

  private fun GeneratedModel.declaredProperties(
    inherited: List<GeneratedModelProperty>,
    discriminatorName: String? = null,
  ): List<GeneratedModelProperty> {
    // Inherited entries already include the child's effective restrictions, even when a redeclaration omits them.
    val inheritedByWireName = inherited.associateBy { it.wireName }
    return properties.filterNot { it.name == discriminatorName }.map { inheritedByWireName[it.wireName] ?: it }
  }

  private fun List<GeneratedModelProperty>.withoutOverridesFrom(
    properties: List<GeneratedModelProperty>,
  ): List<GeneratedModelProperty> {
    val overrideWireNames = properties.map { property -> property.serializationName ?: property.name }.toSet()
    return filterNot { property -> (property.serializationName ?: property.name) in overrideWireNames }
  }

  private fun discriminatorValueCode(
    discriminatorProperty: GeneratedModelProperty,
    discriminatorTypeName: TypeName,
    discriminatorValue: String,
  ): CodeBlock {
    val enumModel =
      discriminatorProperty.type
        .modelOrNull(index)
        ?.takeIf { model ->
          model.kind == GeneratedModel.Kind.ENUM
        }
    if (enumModel != null) {
      val memberName = enumModel.requireTypeScriptEnumMemberNameForValue(discriminatorValue, "discriminator")
      if (enumModel.unknownValue == discriminatorValue) {
        return CodeBlock.of("%T.%L(%S)", discriminatorTypeName, memberName, discriminatorValue)
      }
      return CodeBlock.of(
        "%T.%L",
        discriminatorTypeName,
        memberName,
      )
    }
    return CodeBlock.of("%S", discriminatorValue)
  }

  private fun discriminatorLiteralSchema(
    discriminatorProperty: GeneratedModelProperty,
    discriminatorTypeName: TypeName,
    discriminatorValue: String,
  ): CodeBlock {
    val enumModel =
      discriminatorProperty.type
        .modelOrNull(index)
        ?.takeIf { model ->
          model.kind == GeneratedModel.Kind.ENUM
        }
    if (enumModel != null) {
      if (enumModel.unknownValue != null) {
        val memberName = enumModel.requireTypeScriptEnumMemberNameForValue(discriminatorValue, "discriminator")
        val decodedValue =
          if (enumModel.unknownValue == discriminatorValue) {
            CodeBlock.of("%T.%L(%S)", discriminatorTypeName, memberName, discriminatorValue)
          } else {
            CodeBlock.of("%T.%L", discriminatorTypeName, memberName)
          }
        return CodeBlock
          .builder()
          .add(
            "%T.codec(%T.literal(%S), %T.custom<%T>((value) => value instanceof %T), { ",
            Z,
            Z,
            discriminatorValue,
            Z,
            discriminatorTypeName,
            discriminatorTypeName,
          ).add("decode: () => %L, encode: (value) => value.rawValue as %S })", decodedValue, discriminatorValue)
          .build()
      }
      return CodeBlock.of(
        "%T.literal(%T.%L)",
        Z,
        discriminatorTypeName,
        enumModel.requireTypeScriptEnumMemberNameForValue(discriminatorValue, "discriminator"),
      )
    }
    return CodeBlock.of("%T.literal(%S)", Z, discriminatorValue)
  }

  private fun plainDiscriminatedObjectSchemaCode(
    typeName: TypeName.Standard,
    model: GeneratedModel,
    discriminatorName: String,
    discriminatorCases: List<Pair<String?, GeneratedModel>>,
    fallback: GeneratedDiscriminatorFallback? = null,
    schemaTypeName: TypeName.Standard? = null,
  ): CodeBlock {
    val variants =
      discriminatorCases.map { (mappedDiscriminator, caseModel) ->
        val caseTypeName = caseModel.typeName(caseModel.name.toUpperCamelCase())
        val caseSchemaTypeName = caseTypeName.sibling("Schema")
        if (mappedDiscriminator == null || mappedDiscriminator == caseModel.discriminatorValue) {
          CodeBlock.of("    runtime.resolveSchema(%T)", caseSchemaTypeName)
        } else {
          caseModel.mappedDiscriminatorSchema(
            caseTypeName,
            caseSchemaTypeName,
            discriminatorName,
            mappedDiscriminator,
          )
        }
      }
    // Preserving model codecs validate their tags themselves and can have distinct wire/output types.
    // A union composes those codecs without depending on ZodObject discriminator metadata.
    val fallbackSchema =
      fallback?.let {
        val fallbackTypeName = it.hierarchy.typeName(it.modelName.toUpperCamelCase())
        CodeBlock.of("runtime.resolveSchema(%T)", fallbackTypeName.sibling("Schema"))
      }

    return CodeBlock
      .builder()
      .add("export const %LSchema", typeName.simpleName())
      .apply {
        schemaTypeName?.let { add(": %T", SCHEMA_LIKE.parameterized(it)) }
      }.add(" = %Q((runtime: %T) => {\n", DEFINE_MODEL_SCHEMA, SCHEMA_RUNTIME)
      .add("  const branchesSchema = %T.union([\n", Z)
      .add(variants.joinToCode(",\n"))
      .add("\n  ]);\n")
      .apply {
        val checked = applyUnionCommonConstraints(model, typeName, "branchesSchema")
        if (fallbackSchema != null) {
          add(
            "  const wireSchema = %Q(%L, ",
            SymbolSpec.importsName("unionWithUnknown", "@outfoxx/sunday"),
            checked,
          )
          add(fallbackSchema)
          add(");\n")
        } else {
          add("  const wireSchema = %L;\n", checked)
        }
        if (schemaTypeName == null) {
          add("  return wireSchema;\n")
        } else {
          add("  return wireSchema as %T.ZodType<%T>;\n", Z, schemaTypeName)
        }
      }.add("});\n")
      .build()
  }

  private fun GeneratedModel.mappedDiscriminatorSchema(
    typeName: TypeName.Standard,
    schemaTypeName: TypeName.Standard,
    discriminatorName: String,
    discriminatorValue: String,
  ): CodeBlock {
    val discriminatorProperty =
      (inheritedProperties(null) + properties)
        .firstOrNull { property -> property.name == discriminatorName }
        ?: return CodeBlock.of("    runtime.resolveSchema(%T)", schemaTypeName)
    val inherited = inheritedProperties(null)
    val declared = declaredProperties(inherited)
    val serializable = inherited.withoutOverridesFrom(declared) + declared
    return plainObjectSchemaCode(
      typeName,
      typeName,
      serializable.filterNot { it.name == discriminatorProperty.name },
      this,
      leafDiscriminator = discriminatorProperty to discriminatorValue,
      inlineSchema = true,
    )
  }

  private fun plainExternallyDiscriminatedObjectSchemaCode(
    typeName: TypeName.Standard,
    childModels: List<GeneratedModel>,
    schemaTypeName: TypeName.Standard? = null,
  ): CodeBlock {
    val variants =
      childModels.map { childModel ->
        val childTypeName = childModel.typeName(childModel.name.toUpperCamelCase())
        childTypeName.sibling("Schema")
      }

    return CodeBlock
      .builder()
      .add("export const %LSchema", typeName.simpleName())
      .apply {
        schemaTypeName?.let { add(": %T", SCHEMA_LIKE.parameterized(it)) }
      }.add(" = %Q((runtime: %T) => {\n", DEFINE_MODEL_SCHEMA, SCHEMA_RUNTIME)
      .apply {
        if (variants.isEmpty()) {
          add("  return %T.looseObject({});\n", Z)
        } else {
          add("  return %T.union([\n", Z)
          add(
            variants
              .map { childSchemaTypeName -> CodeBlock.of("    runtime.resolveSchema(%T)", childSchemaTypeName) }
              .joinToCode(",\n"),
          )
          add("\n  ]);\n")
        }
      }.add("});\n")
      .build()
  }

  private fun discriminatedObjectSchemaCode(
    typeName: TypeName.Standard,
    model: GeneratedModel,
    childModels: List<GeneratedModel>,
    fallback: GeneratedDiscriminatorFallback? = null,
  ): CodeBlock {
    val variants =
      childModels.map { childModel ->
        val childTypeName = childModel.typeName(childModel.name.toUpperCamelCase())
        childTypeName.companionSchemaTypeName()
      }
    return CodeBlock
      .builder()
      .add(
        "export const %LSchema = %Q((runtime: %T) => {\n",
        typeName.simpleName(),
        DEFINE_MODEL_SCHEMA,
        SCHEMA_RUNTIME,
      ).add("  const wireSchema = %T.union([\n", Z)
      .add(
        variants
          .map { childSchemaTypeName -> CodeBlock.of("runtime.resolveSchema(%T)", childSchemaTypeName) }
          .joinToCode(",\n"),
      ).add("\n  ]);\n")
      .apply {
        val checked = applyUnionCommonConstraints(model, typeName, "wireSchema")
        if (fallback == null) {
          add("  return %T.codec(%L, %T.instanceof(%T), {\n", Z, checked, Z, typeName)
        } else {
          add("  const knownSchema = %T.codec(%L, %T.instanceof(%T), {\n", Z, checked, Z, typeName)
        }
      }.add("    decode: (value) => value as %T,\n", typeName)
      .add("    encode: (value) => value as z.infer<typeof wireSchema>,\n")
      .add("  });\n")
      .apply {
        if (fallback != null) {
          val fallbackTypeName = fallback.hierarchy.typeName(fallback.modelName.toUpperCamelCase())
          add(
            "  return %Q(knownSchema, runtime.resolveSchema(%T));\n",
            SymbolSpec.importsName("unionWithUnknown", "@outfoxx/sunday"),
            fallbackTypeName.sibling("Schema"),
          )
        } else {
          add("\n")
        }
      }.add("});\n")
      .build()
  }

  private fun GeneratedModel.unionDiscriminatorCases(): List<Pair<String?, GeneratedModel>> =
    aliases.mapNotNull { it.modelOrNull(index) }.flatMap { child ->
      val mappings = discriminatorMappings.filterValues { it.modelOrNull(index) == child }.keys
      if (mappings.isNotEmpty()) {
        mappings.map { it to child }
      } else {
        val value =
          modelProperties
            .fields(child)
            .firstOrNull { it.wireName == discriminator }
            ?.effective
            ?.allowedValues
            ?.singleOrNull() as? String
        listOf((value ?: child.discriminatorValue) to child)
      }
    }

  private fun unionSchemaCode(
    typeName: TypeName.Standard,
    model: GeneratedModel,
    schemaTypeName: TypeName.Standard? = null,
  ): CodeBlock {
    // Zod's discriminator lookup uses a prototype-bearing object internally.
    val guardDiscriminator = if (model.discriminator == "__proto__") "tag" else model.discriminator
    if (nominalTypes.branches(model).isNotEmpty()) {
      nominalTypes.unionType(model)
      val schemas = model.aliases.map { typeRegistry.schemaInitializer(it.typeName(typeName)) }
      return CodeBlock
        .builder()
        .add("export const %LSchema = %T.union([", typeName.simpleName(), Z)
        .add(schemas.joinToCode(", "))
        .add("], {error: %S})", "No branch matched ${model.name}")
        .apply {
          if (model.unionMode == GeneratedModel.UnionMode.ONE_OF) {
            add(".superRefine((value, context) => {\n")
            add("  const matches = [")
              .add(schemas.joinToCode(", "))
              .add("].filter(schema => schema.safeParse(value).success).length;\n")
            add(
              "  if (matches !== 1) context.addIssue({code: 'custom', message: %S});\n",
              "Ambiguous value for ${model.name}: multiple branches matched",
            )
            add("})")
          }
        }.add(";\n")
        .build()
    }
    val aliasSchemas =
      model.aliases.map { alias ->
        CodeBlock
          .builder()
          .add("runtime.resolveSchema(")
          .add(typeRegistry.schemaInitializer(alias.typeName(typeName)))
          .add(")")
          .build()
      }
    val fallbackSchema =
      discriminatorFallbacks[model]?.let { fallback ->
        val fallbackTypeName = model.typeName(fallback.modelName.toUpperCamelCase())
        CodeBlock.of("runtime.resolveSchema(%T)", fallbackTypeName.sibling("Schema"))
      }
    val schemas = aliasSchemas

    return CodeBlock
      .builder()
      .add("export const %LSchema", typeName.simpleName())
      .apply {
        schemaTypeName?.let { add(": %T", SCHEMA_LIKE.parameterized(it)) }
      }.add(" = %Q((runtime: %T) => {\n", DEFINE_MODEL_SCHEMA, SCHEMA_RUNTIME)
      .apply {
        if (model.discriminator != null) {
          add("  const discriminatorSchema = %T.discriminatedUnion(%S, [\n", Z, guardDiscriminator)
          add(
            model
              .unionDiscriminatorCases()
              .map { (mapped, child) ->
                CodeBlock.of(
                  "%T.object({ %L: %T.literal(%S) })",
                  Z,
                  objectPropertyKey(requireNotNull(guardDiscriminator)),
                  Z,
                  mapped ?: child.discriminatorValue ?: child.name,
                )
              }.joinToCode(",\n"),
          )
          add("\n  ]);\n")
        }
        add("  const branchesSchema = %T.union([\n", Z)
      }.add(schemas.joinToCode(",\n"))
      .add("\n  ]);\n")
      .apply {
        if (model.discriminator != null) {
          // Model codecs retain raw unknown fields and may rename keys; inspect the tag without transforming the input.
          add(
            "  const discriminatedSchema = %T.custom<%T.input<typeof branchesSchema>>(value => discriminatorSchema.safeParse(%L).success).pipe(branchesSchema);\n",
            Z,
            Z,
            if (model.discriminator ==
              "__proto__"
            ) {
              "typeof value === 'object' && value !== null ? {tag: (value as Record<string, unknown>)['__proto__']} : value"
            } else {
              "value"
            },
          )
        }
        var selectedSchema = if (model.discriminator != null) "discriminatedSchema" else "branchesSchema"
        if (model.unionMode == GeneratedModel.UnionMode.ONE_OF) {
          // Count matches on the wire value before branch codecs construct model instances.
          add("  const oneOfSchema = %T.custom<%T.input<typeof branchesSchema>>(value => [", Z, Z)
          add(schemas.joinToCode(", "))
          add(
            "].filter(schema => schema.safeParse(value).success).length === 1, {error: %S}).pipe(%L);\n",
            "Expected exactly one matching branch for ${model.name}",
            selectedSchema,
          )
          selectedSchema = "oneOfSchema"
        }
        val checked = applyUnionCommonConstraints(model, typeName, selectedSchema)
        if (model.aliases.isNotEmpty() && model.aliases.all { it.modelOrNull(index)?.isProblemModel() == true }) {
          add(
            "  const wireSchema = %Q(%L);\n",
            SymbolSpec.importsName("createProblemUnionCodec", "@outfoxx/sunday"),
            checked,
          )
        } else {
          add("  const wireSchema = %L;\n", checked)
        }
        if (fallbackSchema != null) {
          add(
            "  return %Q(wireSchema, ",
            SymbolSpec.importsName("unionWithUnknown", "@outfoxx/sunday"),
          )
          add(fallbackSchema)
          add(");\n")
        } else if (schemaTypeName != null) {
          add("  return wireSchema as %T.ZodType<%T>;\n", Z, schemaTypeName)
        } else {
          add("  return wireSchema;\n")
        }
      }.add("});\n")
      .build()
  }

  private fun CodeBlock.Builder.applyUnionCommonConstraints(
    model: GeneratedModel,
    owner: TypeName.Standard,
    schema: String,
  ): String {
    if (!modelProperties.hasUnionCommonRules(model)) return schema
    add("  const commonSchema = ")
    add(
      plainObjectSchemaCode(
        owner,
        owner,
        modelProperties.unionCommonProperties(model),
        model,
        inlineSchema = true,
      ),
    )
    add(";\n")
    add(
      "  const commonCheckedSchema = %Q(%L, commonSchema%L);\n",
      SymbolSpec.importsName("withModelConstraints", "@outfoxx/sunday"),
      schema,
      model.discriminator?.let { name ->
        val field = modelProperties.fields(model).firstOrNull { it.effective.name == name || it.wireName == name }
        CodeBlock.of(", %S", field?.wireName ?: name)
      } ?: CodeBlock.of(""),
    )
    return "commonCheckedSchema"
  }

  // One name across a generated hierarchy prevents an inherited accessor from hiding a schema field.
  private val extensionFieldName by lazy {
    val names = api.models.flatMap { it.properties }.mapTo(mutableSetOf()) { it.name.typeScriptIdentifierName }
    generateSequence("additionalProperties") { "${it}_" }.first { it !in names }
  }

  private fun GeneratedModel.declaredWireNames(): CodeBlock =
    modelProperties.fields(this).map { CodeBlock.of("%S", it.wireName) }.joinToCode(", ")

  // A literal __proto__ key sets the object's prototype instead of declaring a data property.
  private fun objectPropertyKey(name: String): CodeBlock = CodeBlock.of(if (name == "__proto__") "[%S]" else "%S", name)

  private fun CodeBlock.Builder.applyUnknownFieldPolicy(
    model: GeneratedModel,
    owner: TypeName.Standard,
    schema: String,
  ): String {
    val declaresPrototype = modelProperties.fields(model).any { it.wireName == "__proto__" }
    // Zod drops __proto__ while cloning objects. Keep it as an own data property and validate it explicitly.
    // A codec also avoids a one-way transform, which would disable schema.encode().
    add(
      "  const preservedSchema = %T.codec(%T.custom<%T.input<typeof %L>>(), %T.custom<%T.output<typeof %L>>(), {\n",
      Z,
      Z,
      Z,
      schema,
      Z,
      Z,
      schema,
    )
    for (encoding in listOf(false, true)) {
      add("    %L: (value, context) => {\n", if (encoding) "encode" else "decode")
      if (declaresPrototype) {
        // Zod reads declared keys directly, so an absent optional __proto__ must not resolve to Object.prototype.
        add(
          "      const input = typeof value === 'object' && value !== null && !Array.isArray(value) ? Object.assign(Object.create(null), value) : value;\n",
        )
      }
      add(
        "      const result = %L.%L(%L);\n",
        schema,
        if (encoding) "safeEncode" else "safeParse",
        if (declaresPrototype) "input" else "value",
      )
      add(
        "      if (!result.success) { context.issues.push(...result.error.issues.map(issue => ({...issue, input: undefined}))); return %T.NEVER; }\n",
        Z,
      )
      add("      const entries: [string, unknown][] = Object.entries(result.data);\n")
      if (declaresPrototype) {
        // Recover the schema's converted value, including defaults and nested codecs, rather than the raw input.
        add(
          "      const prototype = wireSchema.shape['__proto__'].%L(input['__proto__']);\n",
          if (encoding) "safeEncode" else "safeParse",
        )
        add(
          "      if (!prototype.success) { context.issues.push(...prototype.error.issues.map(issue => ({...issue, input: undefined, path: ['__proto__', ...issue.path]}))); return %T.NEVER; }\n",
          Z,
        )
        add(
          "      if (Object.hasOwn(input, '__proto__') || prototype.data !== undefined) entries.push(['__proto__', prototype.data]);\n",
        )
      }
      add("      if (typeof value === 'object' && value !== null && Object.hasOwn(value, '__proto__')) {\n")
      add("        const item = (value as {[key: string]: unknown})['__proto__'];\n")
      val matches = modelProperties.patternProperties(model).filter { Regex(it.pattern).containsMatchIn("__proto__") }
      val checks =
        matches
          .map { pattern ->
            CodeBlock
              .builder()
              .add(
                pattern.type.zodSchema(owner, true, pattern.validation, allowedValues = pattern.allowedValues),
              ).apply {
                patternIntegerCheck(pattern.type, "value")?.let { check -> add(".refine((value) => %L)", check) }
              }.build()
          }.toMutableList()
      if (matches.isEmpty() && !declaresPrototype) {
        if (modelProperties.isClosed(model)) {
          add(
            "        context.issues.push({code: 'custom', path: ['__proto__'], input: value, message: 'Additional properties are not allowed'});\n",
          )
        } else {
          modelProperties.additionalProperties(model).forEach { declaration ->
            checks +=
              requireNotNull(declaration.type).zodSchema(
                owner,
                true,
                declaration.validation,
                allowedValues = declaration.allowedValues,
              )
          }
        }
      }
      checks.forEachIndexed { index, check ->
        add("        const checked%L = %L.safeParse(item);\n", index, check)
        add(
          "        if (!checked%L.success) for (const issue of checked%L.error.issues) context.issues.push({...issue, input: undefined, path: ['__proto__', ...issue.path]});\n",
          index,
          index,
        )
      }
      if ((modelProperties.preservesUnknownFields(model, options.preserveUnknownFields) || matches.isNotEmpty()) &&
        !declaresPrototype
      ) {
        add("        entries.push(['__proto__', item]);\n")
      }
      add("      }\n")
      if (!modelProperties.preservesUnknownFields(model, options.preserveUnknownFields)) {
        add("      const declared = new Set<string>([%L]);\n", model.declaredWireNames())
        val matches =
          modelProperties
            .patternProperties(model)
            .map { CodeBlock.of(" || new RegExp(%S).test(key)", it.pattern) }
            .joinToCode("")
        add(
          "      return Object.fromEntries(entries.filter(([key]) => declared.has(key)%L)) as %T.%L<typeof %L>;\n",
          matches,
          Z,
          if (encoding) "input" else "output",
          schema,
        )
      } else {
        add(
          "      return Object.fromEntries(entries) as %T.%L<typeof %L>;\n",
          Z,
          if (encoding) "input" else "output",
          schema,
        )
      }
      add("    },\n")
    }
    add("  });\n")
    return "preservedSchema"
  }

  private fun CodeBlock.Builder.applyPatternPropertyConstraints(
    model: GeneratedModel,
    owner: TypeName.Standard,
    schema: String,
  ): String {
    val patterns = modelProperties.patternProperties(model)
    val additional = modelProperties.additionalProperties(model)
    if (patterns.isEmpty() && additional.isEmpty()) return schema
    val checked = "patternCheckedSchema"
    add("  const %L = %L.superRefine((value, context) => {\n", checked, schema)
    add(
      "    const declared = new Set<string>([%L]);\n",
      modelProperties
        .fields(model)
        .map {
          CodeBlock.of("%S", it.wireName)
        }.joinToCode(", "),
    )
    add("    for (const [key, item] of Object.entries(value)) {\n")
    add("      let matched = declared.has(key);\n")
    patterns.forEach { pattern ->
      add("      if (new RegExp(%S).test(key)) {\n", pattern.pattern)
      add("        matched = true;\n")
      add("        const result = ")
      add(pattern.type.zodSchema(owner, true, pattern.validation, allowedValues = pattern.allowedValues))
      patternIntegerCheck(pattern.type, "value")?.let { check -> add(".refine((value) => %L)", check) }
      add(".safeParse(item);\n")
      add(
        "        if (!result.success) for (const issue of result.error.issues) context.addIssue({...issue, path: [key, ...issue.path]});\n",
      )
      add("      }\n")
    }
    if (modelProperties.isClosed(model)) {
      add(
        "      if (!matched) context.addIssue({code: 'custom', path: [key], message: 'Additional properties are not allowed'});\n",
      )
    }
    additional.forEach { declaration ->
      add("      if (!matched) {\n        const result = ")
      add(
        requireNotNull(declaration.type).zodSchema(
          owner,
          true,
          declaration.validation,
          allowedValues = declaration.allowedValues,
        ),
      )
      add(".safeParse(item);\n")
      add(
        "        if (!result.success) for (const issue of result.error.issues) context.addIssue({...issue, path: [key, ...issue.path]});\n      }\n",
      )
    }
    add("    }\n  });\n")
    return checked
  }

  private fun patternIntegerCheck(
    type: GeneratedTypeRef,
    value: String,
  ): CodeBlock? {
    val declaration = modelProperties.declarationType(type)
    val check =
      when (declaration.kind) {
        GeneratedTypeRef.Kind.SCALAR ->
          if (declaration.name ==
            "integer"
          ) {
            CodeBlock.of("Number.isInteger(%L)", value)
          } else {
            null
          }
        GeneratedTypeRef.Kind.ARRAY ->
          declaration.arguments.singleOrNull()?.let { element ->
            patternIntegerCheck(element, "element")?.let { CodeBlock.of("%L.every((element) => %L)", value, it) }
          }
        else -> null
      } ?: return null
    return if (modelProperties.acceptsNull(type)) CodeBlock.of("%L == null || %L", value, check) else check
  }

  private fun externallyDiscriminatedObjectSchemaCode(
    typeName: TypeName.Standard,
    properties: List<GeneratedModelProperty>,
    model: GeneratedModel,
  ): CodeBlock =
    CodeBlock
      .builder()
      .add(
        "export const %LSchema = %Q((runtime: %T) => {\n",
        typeName.simpleName(),
        DEFINE_MODEL_SCHEMA,
        SCHEMA_RUNTIME,
      ).add(
        "  const wireSchema = %T.%L({",
        Z,
        if (modelProperties.isClosed(model) &&
          modelProperties.patternProperties(model).isEmpty()
        ) {
          "strictObject"
        } else {
          "looseObject"
        },
      ).apply {
        if (properties.isNotEmpty()) {
          add("\n")
          properties.forEachIndexed { idx, property ->
            add("    %S: ", property.serializationName ?: property.name)
            add(property.zodSchema(typeName))
            if (idx < properties.lastIndex) {
              add(",")
            }
            add("\n")
          }
          add("  ")
        }
      }.add("});\n")
      .apply {
        val schema = applyPatternPropertyConstraints(model, typeName, "wireSchema")
        add("  return %T.codec(%L, %T.instanceof(%T), {\n", Z, schema, Z, typeName)
      }.add(
        "    decode: () => { throw new TypeError(%P); },\n",
        "${typeName.simpleName()} requires external discriminator",
      ).add("    encode: (value) => value as unknown as Record<string, unknown>,\n")
      .add("  });\n")
      .add("});\n")
      .build()

  private fun plainObjectSchemaCode(
    serviceTypeName: TypeName.Standard,
    typeName: TypeName.Standard,
    properties: List<GeneratedModelProperty>,
    model: GeneratedModel,
    schemaTypeName: TypeName.Standard? = null,
    leafDiscriminator: Pair<GeneratedModelProperty, String>? = null,
    inlineSchema: Boolean = false,
  ): CodeBlock {
    val externalDiscriminatedPropertyPairs = properties.externalDiscriminatedPropertyPairs()
    var resolvedWireSchemaName = "wireSchema"

    return CodeBlock
      .builder()
      .apply {
        if (inlineSchema) {
          add("(() => {\n")
        } else {
          add("export const %LSchema", typeName.simpleName())
          schemaTypeName?.let { add(": %T", SCHEMA_LIKE.parameterized(it)) }
          add(" = %Q((runtime: %T) => {\n", DEFINE_MODEL_SCHEMA, SCHEMA_RUNTIME)
        }
      }.add(
        "  const wireSchema = %T.%L({",
        Z,
        if (modelProperties.isClosed(model) &&
          modelProperties.patternProperties(model).isEmpty()
        ) {
          "strictObject"
        } else {
          "looseObject"
        },
      ).apply {
        val wireProperties =
          buildList {
            leafDiscriminator?.let { (property, value) ->
              val discriminatorTypeName = property.type.typeName(serviceTypeName)
              add(property to discriminatorLiteralSchema(property, discriminatorTypeName, value))
            }
            addAll(
              properties.map { property ->
                property to
                  if (property.externalDiscriminator != null) {
                    externalDiscriminatedPropertySchema(property.type.typeName(serviceTypeName))
                  } else {
                    property.problemZodSchema(model, serviceTypeName, typeName)
                  }
              },
            )
          }

        if (wireProperties.isNotEmpty()) {
          add("\n")
          wireProperties.forEachIndexed { idx, (property, propertySchema) ->
            add("    %L: ", objectPropertyKey(property.serializationName ?: property.name))
            add(propertySchema)
            if (idx < wireProperties.lastIndex) {
              add(",")
            }
            add("\n")
          }
          add("  ")
        }
      }.add("});\n")
      .apply {
        resolvedWireSchemaName =
          applyExternalDiscriminatorConstraints(
            externalDiscriminatedPropertyPairs,
            "wireSchema",
            "wireSchema",
            serviceTypeName,
            this,
          )
      }.apply {
        resolvedWireSchemaName = applyPatternPropertyConstraints(model, serviceTypeName, resolvedWireSchemaName)
        resolvedWireSchemaName = applyUnknownFieldPolicy(model, serviceTypeName, resolvedWireSchemaName)
      }.add("  return %L;\n", resolvedWireSchemaName)
      .add(if (inlineSchema) "})()" else "});\n")
      .build()
  }

  private fun localObjectSchemaCode(
    serviceTypeName: TypeName.Standard,
    typeName: TypeName.Standard,
    properties: List<GeneratedModelProperty>,
    model: GeneratedModel,
    leafDiscriminator: Pair<GeneratedModelProperty, String>? = null,
  ): CodeBlock {
    val externalDiscriminatedPropertyPairs = properties.externalDiscriminatedPropertyPairs()
    var resolvedWireSchemaName = "wireSchema"

    return CodeBlock
      .builder()
      .add(
        "export const %LSchema = %Q((runtime: %T) => {\n",
        typeName.simpleName(),
        DEFINE_MODEL_SCHEMA,
        SCHEMA_RUNTIME,
      ).add(
        "  const wireSchema = %T.%L({",
        Z,
        if (modelProperties.isClosed(model) &&
          modelProperties.patternProperties(model).isEmpty()
        ) {
          "strictObject"
        } else {
          "looseObject"
        },
      ).apply {
        val wireProperties =
          buildList {
            leafDiscriminator?.let { (property, value) ->
              val discriminatorTypeName = property.type.typeName(serviceTypeName)
              add(property to discriminatorLiteralSchema(property, discriminatorTypeName, value))
            }
            addAll(
              properties.map { property ->
                property to
                  if (property.externalDiscriminator != null) {
                    externalDiscriminatedPropertySchema(property.type.typeName(serviceTypeName))
                  } else {
                    property.problemZodSchema(model, serviceTypeName)
                  }
              },
            )
          }

        if (wireProperties.isNotEmpty()) {
          add("\n")
          wireProperties.forEachIndexed { idx, (property, propertySchema) ->
            add("    %L: ", objectPropertyKey(property.serializationName ?: property.name))
            add(propertySchema)
            if (idx < wireProperties.lastIndex) {
              add(",")
            }
            add("\n")
          }
          add("  ")
        }
      }.add("});\n")
      .apply {
        resolvedWireSchemaName =
          applyExternalDiscriminatorConstraints(
            externalDiscriminatedPropertyPairs,
            "wireSchema",
            "wireSchema",
            serviceTypeName,
            this,
          )
        resolvedWireSchemaName = applyPatternPropertyConstraints(model, serviceTypeName, resolvedWireSchemaName)
        resolvedWireSchemaName = applyUnknownFieldPolicy(model, serviceTypeName, resolvedWireSchemaName)
        add("  return %T.codec(%L, %T.instanceof(%T), {\n", Z, resolvedWireSchemaName, Z, typeName)
      }.apply {
        if (properties.isEmpty() && !model.preservesExtensions()) {
          add("    decode: () => %Q(%T),\n", CONSTRUCT_VALIDATED_MODEL, typeName)
        } else {
          add("    decode: (value) => %Q(%T, {\n", CONSTRUCT_VALIDATED_MODEL, typeName)
          if (model.preservesExtensions()) {
            add(
              "      %N: Object.fromEntries(Object.entries(value).filter(([key]) => !new Set<string>([%L]).has(key))),\n",
              extensionFieldName,
              model.declaredWireNames(),
            )
          }
          properties.forEachIndexed { idx, property ->
            val propertyName = property.name.typeScriptIdentifierName
            val wireValue = CodeBlock.of("value[%S]", property.serializationName ?: property.name)
            val decodeValue =
              if (property.type.typeName(serviceTypeName).isSetType()) {
                CodeBlock.of("new %T(%L)", SET, wireValue)
              } else {
                wireValue
              }
            add(
              "      %N: %L,",
              propertyName,
              decodeValue,
            )
            if (idx < properties.lastIndex) {
              add("\n")
            }
          }
          add("\n    }),\n")
        }
      }.add("    encode: (value) => ({\n")
      .apply {
        if (model.preservesExtensions()) {
          add(
            "      ...Object.fromEntries(Object.entries(value.%N).filter(([key]) => !new Set<string>([%L]).has(key))),\n",
            extensionFieldName,
            model.declaredWireNames(),
          )
        }
        val encodeProperties =
          buildList<Pair<String, CodeBlock>> {
            leafDiscriminator?.let { (property, value) ->
              val discriminatorTypeName = property.type.typeName(serviceTypeName)
              add(
                Pair(
                  property.serializationName ?: property.name,
                  discriminatorValueCode(property, discriminatorTypeName, value),
                ),
              )
            }
            addAll(
              properties.map { property ->
                val propertyName = property.name.typeScriptIdentifierName
                val propertyValue = CodeBlock.of("value.%N", propertyName)
                val encodeValue =
                  if (property.type.typeName(serviceTypeName).isSetType()) {
                    CodeBlock.of("%T.from(%L)", ARRAY, propertyValue)
                  } else {
                    propertyValue
                  }
                Pair(property.serializationName ?: property.name, encodeValue)
              },
            )
          }

        encodeProperties.forEachIndexed { idx, (wireName, encodeValue) ->
          add(
            "      %L: %L,",
            objectPropertyKey(wireName),
            encodeValue,
          )
          if (idx < encodeProperties.lastIndex) {
            add("\n")
          }
        }
      }.add("\n    }) as unknown as z.infer<typeof %L>,\n", resolvedWireSchemaName)
      .add("  });\n")
      .add("});\n")
      .build()
  }

  private fun List<GeneratedModelProperty>.externalDiscriminatedPropertyPairs():
    List<Pair<GeneratedModelProperty, GeneratedModelProperty>> =
    mapNotNull { property ->
      val externalDiscriminator = property.externalDiscriminator ?: return@mapNotNull null
      val discriminatorProperty =
        firstOrNull { candidate ->
          candidate.name == externalDiscriminator ||
            candidate.serializationName == externalDiscriminator
        }
          ?: error("External discriminator '$externalDiscriminator' not found in object")
      property to discriminatorProperty
    }

  private fun GeneratedModel.externalDiscriminatorTypedTypeName(typeName: TypeName.Standard): TypeName.Standard? =
    typeName
      .nested("Typed")
      .takeIf {
        externalDiscriminatorTypedVariants(properties).isNotEmpty() ||
          externalDiscriminatorTypedFallback(properties, typeName) != null
      }

  private fun GeneratedModel.externalDiscriminatorTypedCode(
    typeName: TypeName.Standard,
    properties: List<GeneratedModelProperty>,
  ): CodeBlock? {
    val variants = externalDiscriminatorTypedVariants(properties)
    val fallbackVariant = externalDiscriminatorTypedFallback(properties, typeName)
    if (variants.isEmpty() && fallbackVariant == null) {
      return null
    }
    val variantTypes =
      variants.map { variant ->
        CodeBlock.of(
          "%T & { %L: %S, %L: %T }",
          typeName,
          variant.discriminatorProperty.name.typeScriptIdentifierName,
          variant.discriminatorValue,
          variant.discriminatedProperty.name.typeScriptIdentifierName,
          variant.discriminatedTypeName,
        )
      } + listOfNotNull(fallbackVariant)

    return CodeBlock
      .builder()
      .add("export namespace %L {\n", typeName.simpleName())
      .add("  export type Typed =\n")
      .indent()
      .indent()
      .add(variantTypes.joinToCode("\n| "))
      .add(";\n")
      .unindent()
      .unindent()
      .add("}\n")
      .build()
  }

  private fun GeneratedModel.externalDiscriminatorTypedFallback(
    properties: List<GeneratedModelProperty>,
    typeName: TypeName.Standard,
  ): CodeBlock? {
    val (discriminatedProperty, discriminatorProperty) =
      properties
        .externalDiscriminatedPropertyPairs()
        .singleOrNull()
        ?: return null
    val discriminatedModel = discriminatedProperty.type.modelOrNull(index) ?: return null
    val fallback =
      discriminatorFallbacks[discriminatedModel]
        ?.takeIf { candidate -> candidate.externallyDiscriminated }
        ?: return null
    val fallbackTypeName = discriminatedModel.typeName(fallback.modelName.toUpperCamelCase())
    return CodeBlock.of(
      "%T & { %L: %T, %L: %T }",
      typeName,
      discriminatorProperty.name.typeScriptIdentifierName,
      discriminatorProperty.type.typeName(typeName).nonUndefinable,
      discriminatedProperty.name.typeScriptIdentifierName,
      fallbackTypeName,
    )
  }

  private fun GeneratedModel.externalDiscriminatorTypedVariants(
    properties: List<GeneratedModelProperty>,
  ): List<ExternalDiscriminatorTypedVariant> {
    val (discriminatedProperty, discriminatorProperty) =
      properties
        .externalDiscriminatedPropertyPairs()
        .singleOrNull()
        ?: return listOf()
    val discriminatedModel = discriminatedProperty.type.modelOrNull(index) ?: return listOf()

    return discriminatedModel.discriminatorCaseModels().map { (mappedDiscriminator, childModel) ->
      val childTypeName = childModel.typeName(childModel.name.toUpperCamelCase())
      ExternalDiscriminatorTypedVariant(
        discriminatedProperty,
        discriminatorProperty,
        childModel.discriminatorValue ?: mappedDiscriminator ?: childModel.name,
        childTypeName,
      )
    }
  }

  private data class ExternalDiscriminatorTypedVariant(
    val discriminatedProperty: GeneratedModelProperty,
    val discriminatorProperty: GeneratedModelProperty,
    val discriminatorValue: String,
    val discriminatedTypeName: TypeName.Standard,
  )

  private fun applyExternalDiscriminatorConstraints(
    externalDiscriminatedProperties: List<Pair<GeneratedModelProperty, GeneratedModelProperty>>,
    baseWireSchemaName: String,
    wireSchemaName: String,
    serviceTypeName: TypeName.Standard,
    schemaCode: CodeBlock.Builder,
  ): String {
    if (externalDiscriminatedProperties.isEmpty()) {
      return wireSchemaName
    }

    if (externalDiscriminatedProperties.size == 1) {
      val constrainedSchemaName = "externallyConstrainedWireSchema1"
      val (discriminatedProperty, discriminatorProperty) = externalDiscriminatedProperties.first()
      schemaCode
        .add("  const %L = ", constrainedSchemaName)
        .add(
          externalDiscriminatorMergedSchema(
            discriminatedProperty,
            discriminatorProperty,
            serviceTypeName,
            baseWireSchemaName,
          ),
        ).add(";\n")
      return constrainedSchemaName
    }

    var constrainedSchemaName = wireSchemaName
    externalDiscriminatedProperties.forEachIndexed { idx, (discriminatedProperty, discriminatorProperty) ->
      val discriminatorSchemaName = "externalDiscriminatorSchema${idx + 1}"
      val nextConstrainedSchemaName = "externallyConstrainedWireSchema${idx + 1}"
      schemaCode
        .add("  const %L = ", discriminatorSchemaName)
        .add(externalDiscriminatorConstraintSchema(discriminatedProperty, discriminatorProperty, serviceTypeName))
        .add(";\n")
        .add(
          "  const %L = %T.intersection(%L, %L);\n",
          nextConstrainedSchemaName,
          Z,
          constrainedSchemaName,
          discriminatorSchemaName,
        )
      constrainedSchemaName = nextConstrainedSchemaName
    }
    return constrainedSchemaName
  }

  private fun externalDiscriminatorMergedSchema(
    discriminatedProperty: GeneratedModelProperty,
    discriminatorProperty: GeneratedModelProperty,
    serviceTypeName: TypeName.Standard,
    baseWireSchemaName: String,
  ): CodeBlock {
    val discriminatedPropertyTypeName = discriminatedProperty.type.typeName(serviceTypeName)
    val discriminatedModel =
      discriminatedProperty.type.modelOrNull(index)
        ?: error("External discriminator property must reference a model")
    val variants =
      discriminatedModel.externalDiscriminatorVariants(serviceTypeName) { childSchema, discriminatorValue ->
        CodeBlock
          .builder()
          .add("%L.extend({ %S: ", baseWireSchemaName, discriminatorProperty.wireName)
          .add(
            discriminatorLiteralSchema(
              discriminatorProperty,
              discriminatorProperty.type.typeName(serviceTypeName),
              discriminatorValue,
            ),
          ).add(", %S: ", discriminatedProperty.wireName)
          .add("runtime.resolveSchema(")
          .add(childSchema)
          .add(")")
          .add(" })")
          .build()
      }
    val fallbackVariant =
      externalDiscriminatorFallbackVariant(
        discriminatedModel,
        discriminatedProperty,
        discriminatorProperty,
        serviceTypeName,
        baseWireSchemaName,
      )

    if (variants.isEmpty() && fallbackVariant == null) {
      return CodeBlock.of("%L", baseWireSchemaName)
    }

    val optionalVariants =
      buildList {
        if (discriminatedPropertyTypeName.isUndefinable) {
          add(
            CodeBlock.of(
              "%L.extend({ %S: %T.undefined().optional() })",
              baseWireSchemaName,
              discriminatedProperty.wireName,
              Z,
            ),
          )
        }
        if (discriminatedPropertyTypeName.isNullable) {
          add(
            CodeBlock.of(
              "%L.extend({ %S: %T.null() })",
              baseWireSchemaName,
              discriminatedProperty.wireName,
              Z,
            ),
          )
        }
      }
    val discriminatorSchema = externalDiscriminatorSchema(discriminatorProperty.wireName, variants, fallbackVariant)

    return if (optionalVariants.isEmpty()) {
      discriminatorSchema
    } else {
      CodeBlock
        .builder()
        .add("%T.union([\n", Z)
        .add((listOf(discriminatorSchema) + optionalVariants).joinToCode(",\n"))
        .add("\n  ])")
        .build()
    }
  }

  private fun externalDiscriminatorConstraintSchema(
    discriminatedProperty: GeneratedModelProperty,
    discriminatorProperty: GeneratedModelProperty,
    serviceTypeName: TypeName.Standard,
  ): CodeBlock {
    val discriminatedPropertyTypeName = discriminatedProperty.type.typeName(serviceTypeName)
    val discriminatedModel =
      discriminatedProperty.type.modelOrNull(index)
        ?: error("External discriminator property must reference a model")
    val variants =
      discriminatedModel.externalDiscriminatorVariants(serviceTypeName) { childSchema, discriminatorValue ->
        CodeBlock
          .builder()
          .add("%T.object({ %S: ", Z, discriminatorProperty.wireName)
          .add(
            discriminatorLiteralSchema(
              discriminatorProperty,
              discriminatorProperty.type.typeName(serviceTypeName),
              discriminatorValue,
            ),
          ).add(", %S: ", discriminatedProperty.wireName)
          .add("runtime.resolveSchema(")
          .add(childSchema)
          .add(")")
          .add(" })")
          .build()
      }
    val fallbackVariant =
      externalDiscriminatorFallbackVariant(
        discriminatedModel,
        discriminatedProperty,
        discriminatorProperty,
        serviceTypeName,
      )

    if (variants.isEmpty() && fallbackVariant == null) {
      return CodeBlock.of("%T.looseObject({})", Z)
    }

    val optionalVariants =
      buildList {
        if (discriminatedPropertyTypeName.isUndefinable) {
          add(CodeBlock.of("%T.object({ %S: %T.undefined().optional() })", Z, discriminatedProperty.wireName, Z))
        }
        if (discriminatedPropertyTypeName.isNullable) {
          add(CodeBlock.of("%T.object({ %S: %T.null() })", Z, discriminatedProperty.wireName, Z))
        }
      }
    val discriminatorSchema = externalDiscriminatorSchema(discriminatorProperty.wireName, variants, fallbackVariant)

    return if (optionalVariants.isEmpty()) {
      discriminatorSchema
    } else {
      CodeBlock
        .builder()
        .add("%T.union([\n", Z)
        .add((optionalVariants + discriminatorSchema).joinToCode(",\n"))
        .add("\n  ])")
        .build()
    }
  }

  private fun GeneratedModel.externalDiscriminatorVariants(
    serviceTypeName: TypeName.Standard,
    variantSchema: (CodeBlock, String) -> CodeBlock,
  ): List<Pair<String, CodeBlock>> =
    discriminatorCaseModels().map { (mappedDiscriminator, childModel) ->
      val childTypeName = childModel.typeName(childModel.name.toUpperCamelCase())
      val discriminatorValue = mappedDiscriminator ?: childModel.discriminatorValue ?: childModel.name
      discriminatorValue to variantSchema(typeRegistry.schemaInitializer(childTypeName), discriminatorValue)
    }

  private fun externalDiscriminatorSchema(
    discriminatorWireName: String,
    variants: List<Pair<String, CodeBlock>>,
    fallbackVariant: CodeBlock? = null,
  ): CodeBlock {
    val knownSchema =
      if (variants.map { it.first }.toSet().size == variants.size) {
        CodeBlock
          .builder()
          .add("%T.discriminatedUnion(%S, [\n", Z, discriminatorWireName)
          .add(variants.map { it.second }.joinToCode(",\n"))
          .add("\n  ])")
          .build()
      } else {
        CodeBlock
          .builder()
          .add("%T.union([\n", Z)
          .add(variants.map { it.second }.joinToCode(",\n"))
          .add("\n  ])")
          .build()
      }
    if (fallbackVariant == null) {
      return knownSchema
    }
    if (variants.isEmpty()) {
      return fallbackVariant
    }
    return CodeBlock
      .builder()
      .add("%T.union([\n", Z)
      .add(knownSchema)
      .add(",\n")
      .add(fallbackVariant)
      .add("\n  ])")
      .build()
  }

  private fun externalDiscriminatorFallbackVariant(
    discriminatedModel: GeneratedModel,
    discriminatedProperty: GeneratedModelProperty,
    discriminatorProperty: GeneratedModelProperty,
    serviceTypeName: TypeName.Standard,
    baseWireSchemaName: String? = null,
  ): CodeBlock? {
    val fallback =
      discriminatorFallbacks[discriminatedModel]
        ?.takeIf { candidate -> candidate.externallyDiscriminated }
        ?: return null
    val fallbackTypeName = discriminatedModel.typeName(fallback.modelName.toUpperCamelCase())
    val mappedValues = fallback.mappedValuesCode()
    return CodeBlock
      .builder()
      .apply {
        if (baseWireSchemaName != null) {
          add("%L.extend({ ", baseWireSchemaName)
        } else {
          add("%T.looseObject({ ", Z)
        }
      }.add(
        "%S: %T.string().refine((value) => ![%L].includes(value)).pipe(",
        discriminatorProperty.wireName,
        Z,
        mappedValues,
      ).add(discriminatorProperty.type.zodSchema(serviceTypeName, required = true))
      .add(
        "), %S: runtime.resolveSchema(%T) })",
        discriminatedProperty.wireName,
        fallbackTypeName.sibling("Schema"),
      ).build()
  }

  private fun GeneratedDiscriminatorFallback.mappedValuesCode(): CodeBlock =
    mappedValues
      .sorted()
      .map { value -> CodeBlock.of("%S", value) }
      .joinToCode(", ")

  private fun externalDiscriminatedPropertySchema(propertyTypeName: TypeName): CodeBlock {
    val schema =
      CodeBlock
        .builder()
        .add("%T.custom<%T>()", Z, propertyTypeName.nonUndefinable)
        .apply {
          if (propertyTypeName.isUndefinable) {
            add(if (propertyTypeName.isNullable) ".nullish()" else ".optional()")
          } else if (propertyTypeName.isNullable) {
            add(".nullable()")
          }
        }
    return schema.build()
  }

  private fun GeneratedModelProperty.problemZodSchema(
    model: GeneratedModel,
    owner: TypeName.Standard,
    lazyRefType: TypeName.Standard? = null,
  ): CodeBlock {
    val wireName = serializationName ?: name
    if (!model.isProblemModel() || wireName !in setOf("type", "title", "status", "detail", "instance")) {
      return zodSchema(owner, lazyRefType)
    }
    if (wireName in setOf("type", "instance")) {
      val stringProperty =
        io.outfoxx.sunday.generator.ir.GeneratedProblemModels.stringReference(this, index::modelOrNull).copy(
          type = GeneratedTypeRef.scalar("string").copy(nullable = type.nullable),
          defaultValue = if (wireName == "type") null else defaultValue,
        )
      // Reference codecs already normalize the wire category; constrain the resulting string directly.
      var schema = stringProperty.copy(allowedValues = null).zodSchema(owner, lazyRefType)
      stringProperty.additionalPatterns.forEach { pattern ->
        schema =
          schema.appendSchemaCall("refine((value) => value === undefined || new RegExp(%S).test(value))", pattern)
      }
      stringProperty.allowedValues?.let { values ->
        val matches = values.map { CodeBlock.of("value === %L", literal(it)) }.toMutableList()
        if (!required) matches.add(0, CodeBlock.of("value === undefined"))
        schema =
          schema.appendSchemaCall(
            "refine((value) => %L)",
            matches.takeIf { it.isNotEmpty() }?.joinToCode(" || ") ?: CodeBlock.of("false"),
          )
      }
      return CodeBlock.of(
        "%Q(%L, %L)",
        SymbolSpec.importsName("createProblemReferenceCodec", "@outfoxx/sunday"),
        schema,
        wireName == "type",
      )
    }
    return CodeBlock.of(
      "%T.pipe(%L)",
      TypeName.namedImport(
        if (wireName ==
          "status"
        ) {
          "ProblemStatusSchema"
        } else {
          "ProblemStringSchema"
        },
        "@outfoxx/sunday",
      ),
      zodSchema(owner, lazyRefType),
    )
  }

  private fun GeneratedModelProperty.zodSchema(
    serviceTypeName: TypeName.Standard,
    lazyRefType: TypeName.Standard? = null,
  ): CodeBlock {
    val schema = type.zodSchema(serviceTypeName, required, validation, lazyRefType, allowedValues)
    val base =
      if (patchDeletionAllowed == false && modelProperties.acceptsNull(type)) {
        CodeBlock.of("%L.refine(value => value !== null, %S)", schema, "Required members cannot be deleted")
      } else {
        schema
      }
    val default = modelProperties.scalarDefault(this)?.takeUnless { required } ?: return base
    val enumModel =
      modelProperties.declarationModel(type)?.takeIf { it.kind == GeneratedModel.Kind.ENUM && it.unknownValue == null }
    val value =
      if (default is String && enumModel != null) {
        CodeBlock.of(
          "%T.%L",
          modelProperties.declarationType(type).copy(nullable = false).typeName(serviceTypeName),
          enumModel.requireTypeScriptEnumMemberNameForValue(default, "default"),
        )
      } else {
        literal(default)
      }
    // Prefault makes the output required; the outer optional preserves omission when encoding requests.
    return CodeBlock
      .builder()
      .add(base)
      .add(".prefault(")
      .add(value)
      .add(").optional()")
      .build()
  }

  private fun GeneratedTypeRef.zodSchema(
    serviceTypeName: TypeName.Standard,
    required: Boolean,
    validation: Map<String, String> = mapOf(),
    lazyRefType: TypeName.Standard? = null,
    allowedValues: List<Any?>? = null,
    runtimeName: String = "runtime",
  ): CodeBlock {
    val schema =
      when (kind) {
        GeneratedTypeRef.Kind.SCALAR ->
          formattedScalarTypeName()?.let { typeName -> runtimeResolvedSchema(typeName, runtimeName = runtimeName) }
            ?: when (name) {
              "boolean" -> CodeBlock.of("%T.boolean()", Z)
              "integer", "number" -> CodeBlock.of("%T.number()", Z)
              "nil" -> CodeBlock.of("%T.null()", Z)
              "string" -> CodeBlock.of("%T.string()", Z)
              else -> typeRegistry.schemaInitializer(typeName(serviceTypeName))
            }

        GeneratedTypeRef.Kind.ARRAY ->
          zodArraySchema(serviceTypeName, runtimeName)

        GeneratedTypeRef.Kind.MAP ->
          CodeBlock
            .builder()
            .add("%T.record(%T.string(), ", Z, Z)
            .add(
              arguments.lastOrNull()?.zodSchema(serviceTypeName, true, runtimeName = runtimeName)
                ?: CodeBlock.of("%T.unknown()", Z),
            ).add(")")
            .build()

        GeneratedTypeRef.Kind.UNION ->
          runtimeResolvedSchema(typeName(serviceTypeName), lazyRefType, runtimeName)

        GeneratedTypeRef.Kind.NAMED ->
          modelOrNull(index)?.let { model ->
            model.aliasedTypeRef()?.zodSchema(
              serviceTypeName,
              true,
              model.validation.filter { (key, value) -> validation[key] != value },
              runtimeName = runtimeName,
            )
          }
            ?: runtimeResolvedSchema(typeName(serviceTypeName), lazyRefType, runtimeName)
      }

    val constraints =
      modelOrNull(index)?.takeIf { it.target("typescript", "typescript")?.typeName != null }?.validation.orEmpty() +
        validation
    val declaration = modelProperties.declarationType(this)
    val enumModel = modelProperties.declarationModel(this)?.takeIf { it.kind == GeneratedModel.Kind.ENUM }
    val wireValidation =
      allowedValues != null ||
        constraints.isNotEmpty() &&
        (
          modelOrNull(index)?.target("typescript", "typescript")?.typeName != null ||
            enumModel != null ||
            modelOrNull(index)?.aliasedTypeRef()?.nullable == true ||
            modelProperties.declarationModel(this)?.nominal == true ||
            declaration.kind == GeneratedTypeRef.Kind.SCALAR &&
            declaration.formattedScalarTypeName() != null
        )
    val constrainedSchema = if (wireValidation) schema else applyZodValidation(schema, constraints)

    val nullableSchema =
      when {
        !required ->
          CodeBlock
            .builder()
            .add(constrainedSchema)
            .add(if (nullable) ".nullish()" else ".optional()")
            .build()

        nullable ->
          CodeBlock
            .builder()
            .add(constrainedSchema)
            .add(".nullable()")
            .build()

        else -> constrainedSchema
      }
    return if (wireValidation) {
      wireConstrainedSchema(nullableSchema, declaration, enumModel, required, constraints, allowedValues, runtimeName)
    } else {
      nullableSchema
    }
  }

  private fun GeneratedTypeRef.wireConstrainedSchema(
    schema: CodeBlock,
    declaration: GeneratedTypeRef,
    enumModel: GeneratedModel?,
    required: Boolean,
    validation: Map<String, String>,
    allowedValues: List<Any?>?,
    runtimeName: String,
  ): CodeBlock {
    val formattedType = declaration.takeIf { it.kind == GeneratedTypeRef.Kind.SCALAR }?.formattedScalarTypeName()
    val primitive =
      when {
        enumModel != null || formattedType != null || declaration.name == "string" -> CodeBlock.of("%T.string()", Z)
        declaration.name in setOf("integer", "number") -> CodeBlock.of("%T.number()", Z)
        declaration.name == "boolean" -> CodeBlock.of("%T.boolean()", Z)
        declaration.kind == GeneratedTypeRef.Kind.ARRAY -> CodeBlock.of("%T.array(%T.unknown())", Z, Z)
        else -> CodeBlock.of("%T.unknown()", Z)
      }
    if (allowedValues?.size == 1 &&
      formattedType == null &&
      enumModel == null &&
      modelProperties.declarationModel(this)?.nominal != true &&
      modelOrNull(index)?.target("typescript", "typescript")?.typeName == null &&
      declaration.name in setOf("string", "integer", "number", "boolean")
    ) {
      val constant = CodeBlock.of("%T.literal(%L)", Z, literal(allowedValues.single()))
      val checked = CodeBlock.of("%L.refine(value => %L.safeParse(value).success)", constant, schema)
      return if (required) checked else checked.appendSchemaCall("optional()")
    }
    val wireType = if (enumModel != null) GeneratedTypeRef.scalar("string") else declaration
    var wire = wireType.applyZodValidation(primitive, validation)
    if (!required) {
      wire = wire.appendSchemaCall(if (nullable) "nullish()" else "optional()")
    } else if (nullable) {
      wire =
        wire.appendSchemaCall("nullable()")
    }
    allowedValues?.let { values ->
      val matches = values.map { CodeBlock.of("value === %L", literal(it)) }.toMutableList()
      if (!required) matches.add(0, CodeBlock.of("value === undefined"))
      wire =
        wire.appendSchemaCall(
          "refine((value) => %L)",
          matches.takeIf { it.isNotEmpty() }?.joinToCode(" || ") ?: CodeBlock.of("false"),
        )
    }
    return CodeBlock
      .builder()
      .add("(() => { const schema = ")
      .add(schema)
      .add("; const wire = ")
      .add(wire)
      .add("; ")
      .apply {
        if (formattedType != null) {
          // Convert non-JSON transport values with the selected codec, then compare the JSON scalar contract.
          add(
            "const jsonSchema = %Q({ ...%N.policy, format: 'json', dateEncoding: %T.ISO8601, " +
              "arrayBufferEncoding: %T.BASE64 }).resolveSchema(",
            SymbolSpec.importsName("createSchemaRuntime", "@outfoxx/sunday"),
            runtimeName,
            TypeName.namedImport("DateEncoding", "@outfoxx/sunday"),
            TypeName.namedImport("ArrayBufferEncoding", "@outfoxx/sunday"),
          )
          add(typeRegistry.schemaInitializer(formattedType))
          add("); ")
        }
      }
      // Retain literal metadata on ordinary enums for Zod's discriminator selection.
      .add(
        "return %L.refine((raw) => { ",
        if (enumModel != null &&
          enumModel.unknownValue == null
        ) {
          CodeBlock.of("schema")
        } else {
          CodeBlock.of("%T.unknown()", Z)
        },
      ).apply {
        if (formattedType != null) {
          add("if (raw != null && typeof raw !== 'string') { ")
          add("const decoded = schema.safeParse(raw); if (!decoded.success || decoded.data == null) return false; ")
          add("const encoded = %T.safeEncode(jsonSchema, decoded.data); ", Z)
          add("return encoded.success && wire.safeParse(encoded.data).success; } ")
        }
      }.add("return wire.safeParse(raw).success; }, 'Invalid scalar wire value').pipe(schema); })()")
      .build()
  }

  private fun GeneratedTypeRef.directZodSchema(
    required: Boolean,
    validation: Map<String, String>,
  ): CodeBlock? {
    val schema =
      when (kind) {
        GeneratedTypeRef.Kind.SCALAR ->
          when (name) {
            "boolean" -> CodeBlock.of("%T.boolean()", Z)
            "integer", "number" -> CodeBlock.of("%T.number()", Z)
            "nil" -> CodeBlock.of("%T.null()", Z)
            "string" -> CodeBlock.of("%T.string()", Z)
            else -> null
          }

        GeneratedTypeRef.Kind.ARRAY ->
          arguments.firstOrNull()?.directZodSchema(true, mapOf())?.let { elementSchema ->
            CodeBlock
              .builder()
              .add("%T.array(", Z)
              .add(elementSchema)
              .add(")")
              .build()
          }

        GeneratedTypeRef.Kind.NAMED ->
          modelOrNull(index)?.aliasedTypeRef()?.directZodSchema(true, mapOf())

        else -> null
      } ?: return null

    val constrainedSchema = applyZodValidation(schema, validation)

    return when {
      !required ->
        CodeBlock
          .builder()
          .add(constrainedSchema)
          .add(if (nullable) ".nullish()" else ".optional()")
          .build()

      nullable ->
        CodeBlock
          .builder()
          .add(constrainedSchema)
          .add(".nullable()")
          .build()

      else -> constrainedSchema
    }
  }

  private fun GeneratedTypeRef.applyZodValidation(
    schema: CodeBlock,
    validation: Map<String, String>,
  ): CodeBlock {
    var constrained = schema

    if (kind == GeneratedTypeRef.Kind.SCALAR && name == "string") {
      constrained =
        when (format?.lowercase()?.ifBlank { null }) {
          "email" -> constrained.appendSchemaCall("email()")
          "uuid" -> constrained.appendSchemaCall("uuid()")
          else -> constrained
        }
    }

    validation["minLength"]?.let { constrained = constrained.appendSchemaCall("min(%L)", it) }
    validation["maxLength"]?.let { constrained = constrained.appendSchemaCall("max(%L)", it) }
    validation["pattern"]
      ?.takeUnless { it.isBlank() || it == ".*" }
      ?.let { constrained = constrained.appendSchemaCall("regex(/%L/)", it) }

    validation["minimum"]?.let {
      constrained =
        if (validation["exclusiveMinimum"] == "true") {
          constrained.appendSchemaCall("gt(%L)", it)
        } else {
          constrained.appendSchemaCall("gte(%L)", it)
        }
    }
    validation["maximum"]?.let {
      constrained =
        if (validation["exclusiveMaximum"] == "true") {
          constrained.appendSchemaCall("lt(%L)", it)
        } else {
          constrained.appendSchemaCall("lte(%L)", it)
        }
    }
    validation["multipleOf"]?.let { constrained = constrained.appendSchemaCall("multipleOf(%L)", it) }
    validation["minItems"]?.let { constrained = constrained.appendSchemaCall("min(%L)", it) }
    validation["maxItems"]?.let { constrained = constrained.appendSchemaCall("max(%L)", it) }

    return constrained
  }

  private fun CodeBlock.appendSchemaCall(
    methodCall: String,
    vararg args: Any,
  ): CodeBlock =
    CodeBlock
      .builder()
      .add(this)
      .add(".")
      .add(methodCall, *args)
      .build()

  private fun runtimeResolvedSchema(
    typeName: TypeName,
    lazyRefType: TypeName.Standard? = null,
    runtimeName: String = "runtime",
  ): CodeBlock =
    if (lazyRefType == null) {
      CodeBlock
        .builder()
        .add("%N.resolveSchema(", runtimeName)
        .add(typeRegistry.schemaInitializer(typeName))
        .add(")")
        .build()
    } else {
      typeRegistry.runtimeSchemaForType(typeName, runtimeName, lazyRefType)
    }

  private fun GeneratedTypeRef.zodArraySchema(
    serviceTypeName: TypeName.Standard,
    runtimeName: String,
  ): CodeBlock {
    val elementSchema =
      arguments.firstOrNull()?.zodSchema(serviceTypeName, true, runtimeName = runtimeName)
        ?: CodeBlock.of("%T.unknown()", Z)

    return CodeBlock
      .builder()
      .add("%T.array(", Z)
      .add(elementSchema)
      .add(")")
      .build()
  }

  private fun GeneratedOperation.operationFunction(
    serviceTypeName: TypeName.Standard,
    typeBuilder: ClassSpec.Builder,
  ): FunctionSpec {
    val signature = operationFunctionSignature(serviceTypeName, defaultOptionalParameters = true)
    val functionBuilder = signature.toBuilder()
    val parameterViews = typeScriptParameterViews()

    functionBuilder.addCode(
      transportCall(
        primarySuccessResponse(),
        responseBodyType(primarySuccessResponse(), serviceTypeName),
        parameterViews,
        serviceTypeName,
        typeBuilder,
      ),
    )

    return functionBuilder.build()
  }

  private fun GeneratedOperation.operationFunctionSignature(
    serviceTypeName: TypeName.Standard,
    defaultOptionalParameters: Boolean,
  ): FunctionSpec {
    val successResponse = primarySuccessResponse()
    val responseType = responseBodyType(successResponse, serviceTypeName)
    val wrappedReturnType =
      when (exchange) {
        GeneratedExchange.REQUEST -> TRANSPORT_REQUEST.parameterized(transportTypeVariable)
        GeneratedExchange.RESPONSE -> RESPONSE
        null ->
          if (streaming == null) {
            when {
              isNullableOperation ->
                NULLABLE_OPERATION.parameterized(requestBodyType(serviceTypeName), responseType, transportTypeVariable)
              requestBody.isTypeScriptStreamingRequestBody ->
                STREAMING_OPERATION.parameterized(responseType, transportTypeVariable)
              else ->
                OPERATION.parameterized(requestBodyType(serviceTypeName), responseType, transportTypeVariable)
            }
          } else {
            responseType
          }
      }
    val functionReturnType =
      when (streaming?.kind) {
        GeneratedStreaming.Kind.EVENT_SOURCE -> EVENT_SOURCE
        GeneratedStreaming.Kind.EVENT_STREAM -> parameterizedType(ASYNC_ITERABLE, responseType)
        else -> if (exchange == null) wrappedReturnType else parameterizedType(PROMISE, wrappedReturnType)
      }
    val functionBuilder =
      FunctionSpec
        .builder(id.typeScriptIdentifierName)
        .returns(functionReturnType)
    val parameterViews = typeScriptParameterViews()

    parameterViews
      .filterNot { parameter -> parameter.isConstant }
      .forEach { parameter ->
        val parameterSpec = parameter.parameterSpec(serviceTypeName)
        functionBuilder.addParameter(
          if (defaultOptionalParameters) {
            if (parameter.defaultValue != null) {
              parameterSpec
                .toBuilder()
                .defaultValue(parameter.source.defaultValueCode(serviceTypeName, parameter.defaultValue))
                .build()
            } else {
              methodParameter(parameterSpec)
            }
          } else {
            parameterSpec.toBuilder().optional(parameterSpec.type.isOptional).build()
          },
        )
      }

    requestBody?.let { body ->
      val bodyParameter =
        ParameterSpec
          .builder("body", requestBodyType(serviceTypeName).let { if (body.required) it else it.undefinable })
          .build()
      functionBuilder.addParameter(
        if (defaultOptionalParameters) {
          methodParameter(bodyParameter)
        } else {
          bodyParameter.toBuilder().optional(bodyParameter.type.isOptional).build()
        },
      )
    }

    if (streaming != null || exchange != null) {
      functionBuilder.addParameter("signal", ABORT_SIGNAL, true)
    }

    return functionBuilder.build()
  }

  private fun GeneratedOperation.requestBodyType(serviceTypeName: TypeName.Standard): TypeName =
    if (requestBody.isTypeScriptStreamingRequestBody) {
      STREAMING_BODY
    } else {
      requestBody?.type?.typeName(serviceTypeName)?.nonUndefinable ?: VOID
    }

  private fun responseBodyType(
    response: GeneratedResponse?,
    serviceTypeName: TypeName.Standard,
  ): TypeName =
    response
      ?.takeUnless { it.isNoContent }
      ?.type
      ?.typeName(serviceTypeName)
      ?.nonUndefinable
      ?: VOID

  private val GeneratedOperation.isNullableOperation: Boolean
    get() = nullify != null && exchange == null && streaming == null

  private fun io.outfoxx.sunday.generator.ir.GeneratedProblem.typeName(): TypeName.Standard {
    val simpleName = name.toUpperCamelCase()
    val directory = target("typescript", "typescript")?.modelModuleName
    val path = listOfNotNull(directory, simpleName.camelCaseToKebabCase()).joinToString("/")
    return typeRegistry.generatedTypeName(simpleName, path)
  }

  private fun GeneratedOperation.typeScriptParameterViews() =
    NameAllocator().let { names ->
      operationParameterViews(
        identifierName = { parameter -> parameter.name.typeScriptIdentifierName },
        allocateName = { parameter, proposedName -> names.newName(proposedName, parameter) },
      )
    }

  private fun GeneratedOperation.transportCall(
    response: GeneratedResponse?,
    returnType: TypeName,
    parameters: List<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter>,
    serviceTypeName: TypeName.Standard,
    typeBuilder: ClassSpec.Builder,
  ): CodeBlock {
    val parameterSchemaProperties = parameterSchemaProperties(parameters, serviceTypeName, typeBuilder)

    if (streaming != null) {
      return streamingTransportCall(
        response,
        returnType,
        parameters,
        parameterSchemaProperties,
        serviceTypeName,
        typeBuilder,
      )
    }

    if (exchange == null) {
      return operationCall(response, returnType, parameters, parameterSchemaProperties, serviceTypeName, typeBuilder)
    }

    val requestBodyTypeProperty =
      requestBody?.takeUnless { it.isTypeScriptStreamingRequestBody }?.type?.let { type ->
        val propertyName = "${id.typeScriptIdentifierName}BodyType"
        val typeName = type.typeName(serviceTypeName)
        addTypeProperty(
          typeBuilder,
          propertyName,
          typeName,
          initializer = type.schemaInitializer(serviceTypeName, typeName),
        )
        propertyName
      }
    val factoryMethod =
      when (exchange) {
        GeneratedExchange.REQUEST -> "transportRequest"
        GeneratedExchange.RESPONSE -> "transportResponse"
      }

    return CodeBlock
      .builder()
      .add("%[return this.transport.%L(\n", factoryMethod)
      .add(spec(serviceTypeName, returnType, requestBodyTypeProperty, response, parameters, parameterSchemaProperties))
      .add("%]\n)")
      .apply {
        if (exchange == GeneratedExchange.REQUEST) {
          add(" as %T<%T>", PROMISE, TRANSPORT_REQUEST.parameterized(transportTypeVariable))
        }
      }.add(";\n")
      .build()
  }

  private fun GeneratedOperation.operationCall(
    response: GeneratedResponse?,
    returnType: TypeName,
    parameters: List<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter>,
    parameterSchemaProperties: Map<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter, String>,
    serviceTypeName: TypeName.Standard,
    typeBuilder: ClassSpec.Builder,
  ): CodeBlock {
    val requestBodyTypeProperty =
      requestBody?.takeUnless { it.isTypeScriptStreamingRequestBody }?.type?.let { type ->
        val propertyName = "${id.typeScriptIdentifierName}BodyType"
        val typeName = type.typeName(serviceTypeName)
        addTypeProperty(
          typeBuilder,
          propertyName,
          typeName,
          initializer = type.schemaInitializer(serviceTypeName, typeName),
        )
        propertyName
      }
    val returnTypeProperty =
      response?.takeUnless { it.isNoContent }?.type?.let { type ->
        val propertyName = "${id.typeScriptIdentifierName}ReturnType"
        val typeName = type.typeName(serviceTypeName)
        addTypeProperty(
          typeBuilder,
          propertyName,
          typeName,
          initializer = type.schemaInitializer(serviceTypeName, typeName),
        )
        propertyName
      }

    val createOperation =
      when {
        isNullableOperation -> CREATE_NULLABLE_OPERATION
        requestBody.isTypeScriptStreamingRequestBody -> CREATE_STREAMING_OPERATION
        else -> CREATE_OPERATION
      }

    val builder = CodeBlock.builder()
    builder.add("%[return %Q(this.transport, {\n", createOperation)
    builder.add("request: ")
    builder.add(
      spec(
        serviceTypeName,
        returnType,
        requestBodyTypeProperty,
        response,
        parameters,
        parameterSchemaProperties,
        includeSignal = false,
      ),
    )
    if (returnTypeProperty != null) {
      builder.add(",\nresponseType: %L", returnTypeProperty)
    }
    nullify?.takeIf { isNullableOperation }?.let { nullify ->
      builder.add("%]\n}, {\n")
      builder.indent()
      builder.add(nullifySpecCode(nullify))
      builder.unindent()
      builder.add(");\n")
    } ?: builder.add("%]\n});\n")

    return builder.build()
  }

  private fun nullifySpecCode(nullify: GeneratedNullify): CodeBlock {
    val problemMatchers =
      nullify.problems
        .mapNotNull { problem -> problem.problemOrNull(index) }
        .map { problem -> CodeBlock.of("(problem) => problem instanceof %T", problem.typeName()) }

    return CodeBlock
      .builder()
      .add("statuses: [")
      .add(nullify.statuses.map { CodeBlock.of("%L", it) }.joinToCode(", "))
      .add("],\n")
      .add("problemTypes: [")
      .add(problemMatchers.joinToCode(", "))
      .add("]\n}")
      .build()
  }

  private fun GeneratedOperation.streamingTransportCall(
    response: GeneratedResponse?,
    returnType: TypeName,
    parameters: List<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter>,
    parameterSchemaProperties: Map<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter, String>,
    serviceTypeName: TypeName.Standard,
    typeBuilder: ClassSpec.Builder,
  ): CodeBlock =
    when (streaming?.kind) {
      GeneratedStreaming.Kind.EVENT_STREAM ->
        eventStreamTransportCall(
          response,
          returnType,
          parameters,
          parameterSchemaProperties,
          serviceTypeName,
          typeBuilder,
        )

      else ->
        CodeBlock
          .builder()
          .add("%[return this.transport.eventSource(\n")
          .add(spec(serviceTypeName, returnType, null, response, parameters, parameterSchemaProperties))
          .add("%]\n);\n")
          .build()
    }

  private fun GeneratedOperation.eventStreamTransportCall(
    response: GeneratedResponse?,
    returnType: TypeName,
    parameters: List<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter>,
    parameterSchemaProperties: Map<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter, String>,
    serviceTypeName: TypeName.Standard,
    typeBuilder: ClassSpec.Builder,
  ): CodeBlock =
    when (streaming?.eventMode) {
      GeneratedStreaming.EventMode.DISCRIMINATED ->
        discriminatedEventStreamTransportCall(
          response,
          returnType,
          parameters,
          parameterSchemaProperties,
          serviceTypeName,
          typeBuilder,
        )

      else -> {
        val eventTypeProperty = "${id.typeScriptIdentifierName}EventType"
        response?.type?.let { type ->
          addTypeProperty(
            typeBuilder,
            eventTypeProperty,
            returnType,
            initializer = type.schemaInitializer(serviceTypeName, returnType),
          )
        } ?: addTypeProperty(typeBuilder, eventTypeProperty, returnType)
        CodeBlock
          .builder()
          .add("%[return this.transport.eventStream<%T>(\n", returnType)
          .add(spec(serviceTypeName, returnType, null, response, parameters, parameterSchemaProperties))
          .add(",\n")
          .add("(decoder, event, id, data) => decoder.decodeText(data, %L)%]\n);\n", eventTypeProperty)
          .build()
      }
    }

  private fun GeneratedOperation.discriminatedEventStreamTransportCall(
    response: GeneratedResponse?,
    returnType: TypeName,
    parameters: List<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter>,
    parameterSchemaProperties: Map<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter, String>,
    serviceTypeName: TypeName.Standard,
    typeBuilder: ClassSpec.Builder,
  ): CodeBlock {
    val eventTypes =
      response
        ?.type
        ?.flattenedUnionTypes()
        .orEmpty()
        .filter { type -> type.kind == GeneratedTypeRef.Kind.NAMED }

    val eventTypeProperties =
      eventTypes.mapIndexed { idx, type ->
        val typeName = type.typeName(serviceTypeName)
        val propertyName = "${id.typeScriptIdentifierName}EventType${idx + 1}"
        addTypeProperty(typeBuilder, propertyName, typeName)
        type.eventDiscriminatorValue(typeName) to propertyName
      }

    return CodeBlock
      .builder()
      .add("%[return this.transport.eventStream<%T>(\n", returnType)
      .add(spec(serviceTypeName, returnType, null, response, parameters, parameterSchemaProperties))
      .add(",\n")
      .add(discriminatedEventDecoder(eventTypeProperties))
      .add("%]\n);\n")
      .build()
  }

  private fun discriminatedEventDecoder(eventTypeProperties: List<Pair<String, String>>): CodeBlock =
    CodeBlock
      .builder()
      .add("(decoder, event, id, data, logger) => {\n")
      .add("  switch (event) {\n")
      .apply {
        eventTypeProperties.forEach { (discriminatorValue, propertyName) ->
          add("  case %S: return decoder.decodeText(data, %L);\n", discriminatorValue, propertyName)
        }
      }.add(
        $$"""
        |  default:
        |    logger?.error?.(`Unknown event type, ignoring event: event=${event}`);
        |    return undefined;
        |  }
        |},
        """.trimMargin(),
      ).build()

  private fun GeneratedTypeRef.eventDiscriminatorValue(typeName: TypeName): String =
    modelOrNull(index)?.discriminatorValue
      ?: (typeName as? TypeName.Standard)?.simpleName()
      ?: typeName.toString()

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

  private fun GeneratedOperation.spec(
    serviceTypeName: TypeName.Standard,
    returnType: TypeName,
    requestBodyTypeProperty: String?,
    response: GeneratedResponse?,
    parameters: List<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter>,
    parameterSchemaProperties: Map<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter, String>,
    includeSignal: Boolean = true,
  ): CodeBlock {
    val builder = CodeBlock.builder()
    val headerParameters = parameters.withLocation(GeneratedParameter.Location.HEADER)
    val contentTypeParameter = headerParameters.contentTypeParameterOrNull()

    builder.add("{%>")
    builder.add("\nmethod: %S,", requestMethod())
    builder.add("\npathTemplate: %S,", path)
    val security = securityByService[serviceTypeName]?.get(this)
    if (options.generateClientConfig) {
      builder.add(
        "\nsecurity: this.clientSettings?.bindings[%S] ?? %L,",
        id,
        security?.typeScriptBindings() ?: CodeBlock.of("[]"),
      )
    } else if (security != null) {
      builder.add("\nsecurity: %L,", security.typeScriptBindings())
    }

    parameters.withLocation(GeneratedParameter.Location.PATH).takeIf { it.isNotEmpty() }?.let { pathParameters ->
      builder.add("\n")
      builder.add(parametersBlock("pathParameters", pathParameters, parameterSchemaProperties))
      builder.add(",")
    }

    parameters.withLocation(GeneratedParameter.Location.QUERY).takeIf { it.isNotEmpty() }?.let { queryParameters ->
      builder.add("\n")
      builder.add(parametersBlock("queryParameters", queryParameters, parameterSchemaProperties))
      builder.add(",")
    }

    if (requestBody != null) {
      builder.add("\nbody: body,")
      requestBodyTypeProperty?.let { builder.add("\nbodyType: %L,", it) }
      builder.add("\ncontentTypes: %L,", requestBody.contentTypes(contentTypeParameter))
    }

    if (response?.type?.isBinaryBody() == true && returnType != VOID) {
      builder.add("\nbinaryResponse: true,")
    }

    val acceptTypes = response?.mediaTypes?.ifEmpty { defaultMediaTypes } ?: emptyList()
    if (acceptTypes.isNotEmpty() && returnType != VOID) {
      builder.add("\nacceptTypes: %L,", acceptTypes(acceptTypes))
    }

    headerParameters
      .filterNot { parameter -> parameter == contentTypeParameter }
      .takeIf { it.isNotEmpty() }
      ?.let { filteredHeaderParameters ->
        builder.add("\n")
        builder.add(parametersBlock("headers", filteredHeaderParameters, parameterSchemaProperties))
        builder.add(",")
      }

    val checkedParameters = parameters.filter { !it.isConstant && it.type.kind != GeneratedTypeRef.Kind.SCALAR }
    if (checkedParameters.isNotEmpty()) {
      val names = NameAllocator()
      parameters.forEach { names.newName(it.name, it) }
      val runtimeName = names.newName("runtime", "validation runtime")
      builder.add("\nparameterValidation: () => {%>\n")
      builder.add(
        "const %N = %Q({format: 'json', dateEncoding: %T.ISO8601, " +
          "numericDateDecoding: %T.MILLISECONDS_SINCE_EPOCH, " +
          "arrayBufferEncoding: %T.BASE64}, 'request');\n",
        runtimeName,
        SymbolSpec.importsName("createSchemaRuntime", "@outfoxx/sunday"),
        TypeName.namedImport("DateEncoding", "@outfoxx/sunday"),
        TypeName.namedImport("NumericDateDecoding", "@outfoxx/sunday"),
        TypeName.namedImport("ArrayBufferEncoding", "@outfoxx/sunday"),
      )
      checkedParameters.forEach { parameter ->
        if (parameter.isNullable) builder.add("if (%N != null) {\n%>", parameter.name)
        builder.add("%T.encode(", Z)
        builder.add(parameter.type.zodSchema(serviceTypeName, parameter.required, runtimeName = runtimeName))
        builder.add(", %N);\n", parameter.name)
        if (parameter.isNullable) builder.add("%<}\n")
      }
      builder.add("%<},")
    }

    if (includeSignal) {
      builder.add("\nsignal: signal,")
    }
    builder.add("%<\n}")

    return builder.build()
  }

  private fun GeneratedClientSecurity.typeScriptBindings(profile: String? = options.profile): CodeBlock =
    bindings.entries
      .map { (name, binding) ->
        val scheme = schemes.getValue(name)
        val transport = scheme.credentialTransport()
        val flow = (binding.flow ?: GeneratedSecurityBinding.Flow.EXTERNAL).wireName
        CodeBlock
          .builder()
          .apply {
            add("{ scheme: %S, provider: %S, flow: %S,", name, binding.provider, flow)
            profile?.let { add(" profile: %S,", it) }
            add(
              " scopes: [%L],",
              requirement.permissions[name]
                .orEmpty()
                .map { CodeBlock.of("%S", it) }
                .joinToCode(", "),
            )
            mapOf(
              "discoveryUrl" to binding.discoveryUrl,
              "authorizationUrl" to binding.authorizationUrl,
              "tokenUrl" to binding.tokenUrl,
              "refreshUrl" to binding.refreshUrl,
              "audience" to binding.audience,
              "resource" to binding.resource,
            ).forEach { (key, value) -> value?.let { add(" %L: %S,", key, it) } }
            add(" transport: { location: %S, name: %S", transport.location, transport.name)
            transport.prefix?.let { add(", prefix: %S", it) }
            add(" } }")
          }.build()
      }.joinToCode(", ", "[", "]")

  private fun GeneratedOperation.requestMethod(): String =
    when (method.uppercase()) {
      "SUBSCRIBE" -> "GET"
      "PUBLISH" -> "POST"
      else -> method.uppercase()
    }

  private fun parametersBlock(
    fieldName: String,
    parameters: List<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter>,
    parameterSchemaProperties: Map<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter, String>,
  ): CodeBlock {
    val builder = CodeBlock.builder().add("%L: {%>\n", fieldName)

    parameters.forEachIndexed { idx, parameter ->
      val value = parameter.requestValue(parameterSchemaProperties[parameter])
      if (
        parameter.wireName == parameter.name &&
        parameter.source.serializationName == null &&
        parameter.defaultValue == null &&
        !parameter.isNullable &&
        !parameter.isConstant &&
        !parameter.source.hasDirectZodValidation()
      ) {
        builder.add("%L", value)
      } else {
        builder.add("%L: %L", parameter.wireName.quotedIfNotTypeScriptIdentifier, value)
      }

      if (idx < parameters.size - 1) {
        builder.add(",\n")
      }
    }

    builder.add("%<\n}")
    return builder.build()
  }

  private fun GeneratedOperation.parameterSchemaProperties(
    parameters: List<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter>,
    serviceTypeName: TypeName.Standard,
    typeBuilder: ClassSpec.Builder,
  ): Map<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter, String> =
    parameters
      .filter { parameter -> !parameter.isConstant && parameter.source.hasDirectZodValidation() }
      .associateWith { parameter ->
        val propertyName = "${id.typeScriptIdentifierName}${parameter.name.toUpperCamelCase()}ParameterType"
        val parameterTypeName = parameter.source.type.typeName(serviceTypeName)
        val mapped =
          parameter.source.type.containsCustomMapping()
        val direct = parameter.source.type.directZodSchema(parameter.source.required, parameter.source.validation)
        val schema =
          if (mapped) {
            CodeBlock.of(
              "%Q({format: 'json', dateEncoding: %T.ISO8601, numericDateDecoding: 0, arrayBufferEncoding: %T.BASE64}).resolveSchema(%Q((runtime: %T) => %L))",
              SymbolSpec.importsName("createSchemaRuntime", "@outfoxx/sunday"),
              TypeName.namedImport("DateEncoding", "@outfoxx/sunday"),
              TypeName.namedImport("ArrayBufferEncoding", "@outfoxx/sunday"),
              DEFINE_SCHEMA,
              SCHEMA_RUNTIME,
              parameter.source.type.zodSchema(serviceTypeName, parameter.source.required, parameter.source.validation),
            )
          } else {
            direct ?: CodeBlock
              .builder()
              .add(typeRegistry.schemaInitializer(parameterTypeName))
              .apply {
                val model = parameter.source.type.modelOrNull(index)
                if (model != null && (model.nominal || nominalTypes.branches(model).isNotEmpty())) {
                  if (!parameter.source.required) add(".optional()")
                  if (parameter.source.type.nullable) add(".nullable()")
                }
              }.build()
          }
        addTypeProperty(typeBuilder, propertyName, parameterTypeName, schema, schemaLikeType = null)
        propertyName
      }

  private fun io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter.requestValue(
    schemaPropertyName: String?,
  ): CodeBlock {
    val value =
      when {
        isConstant -> literal(constantValue)
        else -> CodeBlock.of("%N", name)
      }

    val mapped =
      source.type.containsCustomMapping()
    val validated =
      schemaPropertyName?.let { CodeBlock.of("%N.%L(%L)", it, if (mapped) "encode" else "parse", value) } ?: value
    if (isConstant || !isNullable) {
      return validated
    }
    return CodeBlock.of("%N == null ? undefined : %L", name, validated)
  }

  private fun GeneratedTypeRef.containsCustomMapping(visited: Set<String> = emptySet()): Boolean {
    if (arguments.any { it.containsCustomMapping(visited) }) return true
    val model = modelOrNull(index) ?: return false
    if (model.name in visited) return false
    if (model.target("typescript", "typescript")?.typeName != null) return true
    val nested = visited + model.name
    return model.aliases.any { it.containsCustomMapping(nested) } ||
      model.properties.any { it.type.containsCustomMapping(nested) }
  }

  private fun GeneratedParameter.hasDirectZodValidation(): Boolean =
    type.containsCustomMapping() ||
      validation.isNotEmpty() ||
      (
        type.kind == GeneratedTypeRef.Kind.SCALAR &&
          type.name == "string" &&
          type.format?.lowercase()?.ifBlank { null } in setOf("email", "uuid")
      )

  private fun Iterable<io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter>.contentTypeParameterOrNull():
    io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter? =
    firstOrNull { parameter ->
      parameter.location == GeneratedParameter.Location.HEADER &&
        parameter.wireName.equals("Content-Type", ignoreCase = true)
    }

  private fun io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter.parameterSpec(
    serviceTypeName: TypeName.Standard,
  ): ParameterSpec =
    ParameterSpec
      .builder(name, source.type.typeName(serviceTypeName).optionalParameterType(source))
      .build()

  private fun addTypeProperty(
    typeBuilder: ClassSpec.Builder,
    propertyName: String,
    typeName: TypeName,
    initializer: CodeBlock = typeRegistry.schemaInitializer(typeName),
    schemaLikeType: TypeName? = typeName,
  ) {
    val typeCodeBuilder = typeBuilder.tags[CodeBlock.Builder::class] as CodeBlock.Builder
    typeCodeBuilder.add("%[const %N", propertyName)
    schemaLikeType?.let { typeCodeBuilder.add(": %T", SCHEMA_LIKE.parameterized(it)) }
    typeCodeBuilder.add(" = ")
    typeCodeBuilder.add(initializer)
    typeCodeBuilder.add(";\n%]")
  }

  private fun GeneratedTypeRef.typeName(serviceTypeName: TypeName.Standard): TypeName {
    val model = modelOrNull(index)
    val typeName =
      when (kind) {
        GeneratedTypeRef.Kind.SCALAR ->
          formattedScalarTypeName() ?: when (name) {
            "boolean" -> BOOLEAN
            "integer", "number" -> NUMBER
            "nil" -> VOID
            "string" -> STRING
            "file" -> ARRAY_BUFFER
            else -> TypeName.implicit("unknown")
          }

        GeneratedTypeRef.Kind.NAMED -> {
          if (model?.target("typescript", "typescript")?.typeName != null) {
            return model.typeName(model.name.toUpperCamelCase()).let { if (nullable) it.nullable else it }
          }
          if (model?.isFreeformMapModel() == true) {
            return recordType(STRING, TypeName.implicit("unknown"))
          }

          val aliasedTypeRef = model?.aliasedTypeRef()
          val simpleName = name.toUpperCamelCase()
          if (aliasedTypeRef != null) {
            aliasedTypeRef.typeName(serviceTypeName)
          } else if (scope != null) {
            serviceTypeName.nested(simpleName)
          } else if (model != null) {
            val modelTypeName = model.typeName(simpleName)
            if (model.isProblemModel()) {
              model.externalDiscriminatorTypedTypeName(modelTypeName) ?: modelTypeName
            } else {
              modelTypeName
            }
          } else {
            typeRegistry.generatedTypeName(simpleName, simpleName.camelCaseToKebabCase())
          }
        }

        GeneratedTypeRef.Kind.ARRAY ->
          parameterizedType(
            if (collection == GeneratedCollectionKind.SET) SET else ARRAY,
            arguments.firstOrNull()?.typeName(serviceTypeName) ?: TypeName.implicit("unknown"),
          )

        GeneratedTypeRef.Kind.MAP ->
          recordType(STRING, arguments.firstOrNull()?.typeName(serviceTypeName) ?: TypeName.implicit("unknown"))

        GeneratedTypeRef.Kind.UNION ->
          TypeName.unionType(*arguments.map { it.typeName(serviceTypeName) }.toTypedArray())
      }

    return if (nullable) {
      TypeName.unionType(typeName, TypeName.NULL)
    } else {
      typeName
    }
  }

  private fun GeneratedTypeRef.schemaTypeName(serviceTypeName: TypeName.Standard): TypeName {
    val model = modelOrNull(index)
    return if (
      kind == GeneratedTypeRef.Kind.NAMED &&
      model != null &&
      scope == null &&
      model.aliasedTypeRef() == null
    ) {
      model.typeName(name.toUpperCamelCase())
    } else {
      typeName(serviceTypeName)
    }
  }

  private fun GeneratedTypeRef.schemaInitializer(
    serviceTypeName: TypeName.Standard,
    outputTypeName: TypeName,
  ): CodeBlock {
    val schemaTypeName = schemaTypeName(serviceTypeName)
    return if (schemaTypeName == outputTypeName) {
      typeRegistry.schemaInitializer(schemaTypeName)
    } else if (schemaTypeName is TypeName.Standard) {
      CodeBlock.of("%T as unknown as %T", schemaTypeName.sibling("Schema"), SCHEMA_LIKE.parameterized(outputTypeName))
    } else {
      val initializer = typeRegistry.schemaInitializer(schemaTypeName)
      CodeBlock.of("%L as unknown as %T", initializer, SCHEMA_LIKE.parameterized(outputTypeName))
    }
  }

  private fun GeneratedTypeRef.formattedScalarTypeName(): TypeName.Standard? =
    when (format?.lowercase()?.ifBlank { null } ?: name.lowercase()) {
      "date",
      "full-date",
      "date-only",
      -> LOCAL_DATE

      "time",
      "partial-time",
      "time-only",
      -> LOCAL_TIME

      "datetime-only",
      "date-time-only",
      -> LOCAL_DATETIME

      "datetime",
      "date-time",
      -> OFFSET_DATETIME

      "uri",
      "url",
      "uri-reference",
      "iri",
      "iri-reference",
      -> URL_TYPE

      "byte", "binary" -> ARRAY_BUFFER
      else -> null
    }

  private fun GeneratedModel.typeName(simpleName: String): TypeName.Standard {
    val target = target("typescript", "typescript")
    target?.typeName?.let { custom ->
      return target.moduleName?.let { TypeName.namedImport(custom, it) } ?: TypeName.implicit(custom)
    }
    val typeSimpleName = simpleName
    val moduleName =
      target?.modelModuleName
        ?: target?.moduleName
    nested
      ?.enclosedIn
      ?.modelOrNull(index)
      ?.let { enclosingModel ->
        val enclosingTypeName = enclosingModel.typeName(enclosingModel.name.toUpperCamelCase())
        return enclosingTypeName.nested(nested.name?.toUpperCamelCase() ?: simpleName)
      }

    val modulePath =
      when {
        moduleName == null -> simpleName.camelCaseToKebabCase()
        else -> "$moduleName/${simpleName.camelCaseToKebabCase()}"
      }

    return typeRegistry.generatedTypeName(typeSimpleName, modulePath)
  }

  private fun GeneratedModel.isFreeformMapModel(): Boolean =
    kind == GeneratedModel.Kind.OBJECT &&
      !modelProperties.isClosed(this) &&
      modelProperties.fields(this).isEmpty() &&
      modelProperties.patternProperties(this).isEmpty() &&
      modelProperties.additionalProperties(this).isEmpty() &&
      discriminator == null &&
      !externallyDiscriminated &&
      discriminatorMappings.isEmpty() &&
      childModels().isEmpty()

  private fun GeneratedModel.aliasedTypeRef(): GeneratedTypeRef? =
    if (target("typescript", "typescript")?.typeName != null) {
      null
    } else {
      when (kind) {
        GeneratedModel.Kind.SCALAR_ALIAS -> aliases.firstOrNull().takeUnless { nominal }
        GeneratedModel.Kind.ARRAY ->
          GeneratedTypeRef(
            kind = GeneratedTypeRef.Kind.ARRAY,
            name = name,
            arguments = aliases.take(1),
            collection = collection,
          )
        GeneratedModel.Kind.MAP ->
          GeneratedTypeRef(
            kind = GeneratedTypeRef.Kind.MAP,
            name = name,
            arguments = aliases.take(1),
          )
        else -> null
      }
    }

  private fun TypeName.Standard.sibling(name: String): TypeName.Standard =
    when (val symbol = base) {
      is SymbolSpec.Imported ->
        TypeName.standard(SymbolSpec.importsName(symbol.value + name, symbol.source))

      is SymbolSpec.Implicit ->
        TypeName.standard(SymbolSpec.implicit(symbol.value + name))
    }

  private fun TypeName.Standard.companionSchemaTypeName(): TypeName.Standard =
    when (val symbol = base) {
      is SymbolSpec.Imported -> {
        val schemaSource =
          if (symbol.source.endsWith(".js")) {
            symbol.source.removeSuffix(".js") + "-schema.js"
          } else {
            symbol.source + "-schema"
          }
        TypeName.standard(SymbolSpec.importsName(symbol.value + "Schema", schemaSource))
      }

      is SymbolSpec.Implicit ->
        TypeName.standard(SymbolSpec.implicit(symbol.value + "Schema"))
    }

  private val GeneratedModelProperty.wireName: String
    get() = serializationName ?: name

  private fun TypeName.optionalParameterType(parameter: GeneratedParameter): TypeName =
    when {
      parameter.defaultValue != null -> nullable.undefinable
      !parameter.required -> undefinable
      else -> this
    }

  private val GeneratedPayload?.isTypeScriptStreamingRequestBody: Boolean
    get() = this?.streaming?.enabledFor(GenerationMode.Client) == true

  private fun TypeName.modelPropertyType(property: io.outfoxx.sunday.generator.ir.GeneratedModelProperty): TypeName =
    property.allowedValues
      ?.takeIf { values -> values.size == 1 && nonOptional.nonNullable in setOf(STRING, NUMBER, BOOLEAN) }
      ?.let { values -> TypeName.implicit(literal(values.single()).toString()) }
      .let { literalType ->
        val valueType = literalType ?: this
        if (!property.required) valueType.undefinable else valueType
      }

  private fun TypeName.isSetType(): Boolean = (nonUndefinable as? TypeName.Parameterized)?.rawType == SET

  private fun methodParameter(parameter: ParameterSpec): ParameterSpec {
    val builder = parameter.toBuilder()

    val type = parameter.type
    if (type.isOptional) {
      builder.defaultValue(CodeBlock.of("%L", if (type.isUndefinable) TypeName.UNDEFINED else TypeName.NULL))
    }

    return builder.build()
  }

  private fun GeneratedPayload.contentTypes(
    contentTypeParameter: io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter?,
  ): CodeBlock {
    contentTypeParameter?.selectedContentTypes()?.let { return it }
    val declared = explicitContentTypes(defaultMediaTypes) ?: return CodeBlock.of("this.defaultContentTypes")
    if (declared.size > 1) {
      return CodeBlock.of(
        "%L.sort((left, right) => {%>\n" +
          "const rank = (type: %T) => {%>\n" +
          "const index = this.defaultContentTypes.findIndex(preferred => preferred.value === type.value);\n" +
          "return index < 0 ? this.defaultContentTypes.length : index;\n%<};\n" +
          "return rank(left) - rank(right);\n%<})",
        mediaTypesArray(declared),
        MEDIA_TYPE,
      )
    }
    return mediaTypesArray(declared)
  }

  private fun io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter.selectedContentTypes(): CodeBlock? {
    val enumModel =
      type
        .modelOrNull(index)
        ?.takeIf { model -> model.kind == GeneratedModel.Kind.ENUM }
        ?: return null
    if (enumModel.values.filterIsInstance<String>().isEmpty()) {
      return null
    }
    return if (enumModel.unknownValue != null) {
      CodeBlock.of("[%T.from(%N.rawValue)]", MEDIA_TYPE, name)
    } else {
      CodeBlock.of("[%T.from(%N)]", MEDIA_TYPE, name)
    }
  }

  private fun acceptTypes(mediaTypes: List<String>): CodeBlock =
    if (mediaTypes == defaultMediaTypes) {
      CodeBlock.of("this.defaultAcceptTypes")
    } else {
      mediaTypesArray(mediaTypes)
    }

  private fun mediaTypesArray(mimeTypes: List<String>): CodeBlock = mediaTypesArray(*mimeTypes.toTypedArray())

  private fun mediaTypesArray(vararg mimeTypes: String): CodeBlock =
    mimeTypes
      .distinct()
      .map {
        mediaType(it)
      }.let { mediaTypeCodes ->
        mediaTypeCodes.joinToCode(prefix = "[", suffix = "]")
      }

  private fun mediaType(value: String) =
    when (value) {
      "text/plain" -> CodeBlock.of("%T.Text", MEDIA_TYPE)
      "text/html" -> CodeBlock.of("%T.HTML", MEDIA_TYPE)
      "application/json" -> CodeBlock.of("%T.JSON", MEDIA_TYPE)
      "application/yaml" -> CodeBlock.of("%T.YAML", MEDIA_TYPE)
      "application/cbor" -> CodeBlock.of("%T.CBOR", MEDIA_TYPE)
      "application/octet-stream" -> CodeBlock.of("%T.OctetStream", MEDIA_TYPE)
      "text/event-stream" -> CodeBlock.of("%T.EventStream", MEDIA_TYPE)
      "application/x-www-form-urlencoded" -> CodeBlock.of("%T.WWWFormURLEncoded", MEDIA_TYPE)
      "application/problem+json" -> CodeBlock.of("%T.Problem", MEDIA_TYPE)
      "application/x-x509-ca-cert" -> CodeBlock.of("%T.X509CACert", MEDIA_TYPE)
      "application/x-x509-user-cert" -> CodeBlock.of("%T.X509UserCert", MEDIA_TYPE)
      "application/json-patch+json" -> CodeBlock.of("%T.JsonPatch", MEDIA_TYPE)
      "application/merge-patch+json" -> CodeBlock.of("%T.MergePatch", MEDIA_TYPE)
      else -> CodeBlock.of("%T.from(%S)", MEDIA_TYPE, value)
    }

  private fun GeneratedModel.typeScriptEnumMemberNameForValue(value: String): String? =
    typeScriptEnumEntries().singleOrNull { entry -> entry.value == value }?.name

  private fun GeneratedModel.requireTypeScriptEnumMemberNameForValue(
    value: String,
    usage: String,
  ): String =
    typeScriptEnumMemberNameForValue(value)
      ?: genError(
        "TypeScript enum '$name' $usage value '$value' does not match any enum value. " +
          "Fix the $usage value or the enum definition.",
      )

  private fun GeneratedModel.typeScriptEnumEntries(): List<TypeScriptEnumEntry> =
    typeScriptEnumEntriesByModel.getOrPut(this) {
      createTypeScriptEnumEntries()
    }

  private fun GeneratedModel.createTypeScriptEnumEntries(): List<TypeScriptEnumEntry> {
    if (enumValueNames.isNotEmpty() && enumValueNames.size != values.size) {
      genError(
        "TypeScript enum '$name' has ${enumValueNames.size} enum value names for ${values.size} enum values. " +
          "Fix x-enum-varnames so it has one entry per enum value.",
      )
    }

    val entries =
      values.mapIndexed { index, value ->
        val memberName =
          if (enumValueNames.isNotEmpty()) {
            enumValueNames[index].trim()
          } else {
            typeScriptEnumMemberName(value)
          }
        validateTypeScriptEnumMemberName(
          memberName,
          value,
          enumValueNames.getOrNull(index),
        )
        TypeScriptEnumEntry(memberName, value)
      }

    entries
      .groupBy { entry -> entry.name }
      .filterValues { duplicates -> duplicates.size > 1 }
      .forEach { (memberName, duplicates) ->
        genError(
          "TypeScript enum '$name' member name '$memberName' is used for multiple values " +
            duplicates.joinToString(", ") { entry -> "'${entry.value}'" } +
            ". Add x-enum-varnames to disambiguate them.",
        )
      }

    return entries
  }

  private fun GeneratedModel.validateTypeScriptEnumMemberName(
    memberName: String,
    value: String,
    explicitName: String?,
  ) {
    if (!typeScriptEnumMemberIdentifierRegex.matches(memberName) || memberName in typeScriptReservedWords) {
      if (explicitName != null) {
        genError(
          "TypeScript enum '$name' x-enum-varnames entry '$explicitName' for value '$value' " +
            "maps to invalid member name '$memberName'. Fix x-enum-varnames with a valid " +
            "TypeScript enum member name.",
        )
      }
      genError(
        "TypeScript enum '$name' value '$value' maps to invalid member name '$memberName'. " +
          "Add x-enum-varnames with a valid TypeScript enum member name.",
      )
    }
  }

  private data class TypeScriptEnumEntry(
    val name: String,
    val value: String,
  )

  private fun GeneratedModel.typeScriptEnumMemberName(value: String): String =
    value.typeScriptEnumConstantName().ifBlank {
      genError(
        "TypeScript enum '$name' value '$value' contains no valid identifier characters. " +
          "Add x-enum-varnames with a valid TypeScript enum member name.",
      )
    }

  private fun String.typeScriptEnumConstantName(): String = enumUpperCamelCase()

  private fun literal(value: Any?): CodeBlock =
    when (value) {
      null -> CodeBlock.of("null")
      is String -> CodeBlock.of("%S", value)
      is Number -> CodeBlock.of("%L", value)
      is Boolean -> CodeBlock.of("%L", value)
      is List<*> -> value.map(::literal).joinToCode(", ", "[", "]")
      is Map<*, *> ->
        value.entries
          .map { (key, entryValue) ->
            CodeBlock.of("[%S]: %L", key.toString(), literal(entryValue))
          }.joinToCode(", ", "{", "}")
      else -> CodeBlock.of("%S", value.toString())
    }

  private companion object {
    val asyncApiOperationMethods = setOf("PUBLISH", "SUBSCRIBE")
    val requiredBaseProblemProperties = setOf("type", "title", "status")
    val optionalBaseProblemProperties = setOf("detail", "instance")
    val typeScriptEnumMemberIdentifierRegex = Regex("[A-Za-z_$][A-Za-z0-9_$]*")
    val typeScriptReservedWords =
      setOf(
        "break",
        "case",
        "catch",
        "class",
        "const",
        "continue",
        "debugger",
        "default",
        "delete",
        "do",
        "else",
        "enum",
        "export",
        "extends",
        "false",
        "finally",
        "for",
        "function",
        "if",
        "import",
        "in",
        "instanceof",
        "new",
        "null",
        "return",
        "super",
        "switch",
        "this",
        "throw",
        "true",
        "try",
        "typeof",
        "var",
        "void",
        "while",
        "with",
        "as",
        "abstract",
        "any",
        "boolean",
        "declare",
        "implements",
        "interface",
        "let",
        "namespace",
        "never",
        "number",
        "of",
        "package",
        "private",
        "protected",
        "public",
        "string",
        "symbol",
        "static",
        "type",
        "undefined",
        "unknown",
        "yield",
      )
  }
}
