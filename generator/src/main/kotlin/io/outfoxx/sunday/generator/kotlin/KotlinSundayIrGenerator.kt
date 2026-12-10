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

package io.outfoxx.sunday.generator.kotlin

import com.squareup.kotlinpoet.ANY
import com.squareup.kotlinpoet.AnnotationSpec
import com.squareup.kotlinpoet.BOOLEAN
import com.squareup.kotlinpoet.BYTE_ARRAY
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.DOUBLE
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.INT
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LIST
import com.squareup.kotlinpoet.LONG
import com.squareup.kotlinpoet.LambdaTypeName
import com.squareup.kotlinpoet.MAP
import com.squareup.kotlinpoet.MemberName
import com.squareup.kotlinpoet.NameAllocator
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.ParameterizedTypeName
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.SET
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.TypeVariableName
import com.squareup.kotlinpoet.UNIT
import com.squareup.kotlinpoet.asTypeName
import com.squareup.kotlinpoet.joinToCode
import io.outfoxx.sunday.generator.GenerationMode
import io.outfoxx.sunday.generator.PayloadUse
import io.outfoxx.sunday.generator.common.HttpStatus
import io.outfoxx.sunday.generator.genError
import io.outfoxx.sunday.generator.ir.GeneratedApi
import io.outfoxx.sunday.generator.ir.GeneratedCollectionKind
import io.outfoxx.sunday.generator.ir.GeneratedExchange
import io.outfoxx.sunday.generator.ir.GeneratedModel
import io.outfoxx.sunday.generator.ir.GeneratedModelProperty
import io.outfoxx.sunday.generator.ir.GeneratedModelScope
import io.outfoxx.sunday.generator.ir.GeneratedNullify
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedParameter
import io.outfoxx.sunday.generator.ir.GeneratedPatchModels
import io.outfoxx.sunday.generator.ir.GeneratedPayload
import io.outfoxx.sunday.generator.ir.GeneratedProblem
import io.outfoxx.sunday.generator.ir.GeneratedProtocolBinding
import io.outfoxx.sunday.generator.ir.GeneratedResponse
import io.outfoxx.sunday.generator.ir.GeneratedServer
import io.outfoxx.sunday.generator.ir.GeneratedService
import io.outfoxx.sunday.generator.ir.GeneratedStreaming
import io.outfoxx.sunday.generator.ir.GeneratedTargetImplementationParameter
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.allowsUnknown
import io.outfoxx.sunday.generator.ir.emit.GeneratedApiIndex
import io.outfoxx.sunday.generator.ir.emit.GeneratedDiscriminatorFallback
import io.outfoxx.sunday.generator.ir.emit.GeneratedMediaSelection
import io.outfoxx.sunday.generator.ir.emit.GeneratedModelProperties
import io.outfoxx.sunday.generator.ir.emit.GeneratedNominalTypes
import io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter
import io.outfoxx.sunday.generator.ir.emit.clientConfigurations
import io.outfoxx.sunday.generator.ir.emit.clientConstructorSecurity
import io.outfoxx.sunday.generator.ir.emit.clientFactoryAlternatives
import io.outfoxx.sunday.generator.ir.emit.clientFactoryProfiles
import io.outfoxx.sunday.generator.ir.emit.clientFactorySecurity
import io.outfoxx.sunday.generator.ir.emit.defaultMediaSelection
import io.outfoxx.sunday.generator.ir.emit.discriminatorFallbackOrNull
import io.outfoxx.sunday.generator.ir.emit.enabledFor
import io.outfoxx.sunday.generator.ir.emit.explicitAcceptTypes
import io.outfoxx.sunday.generator.ir.emit.explicitContentTypes
import io.outfoxx.sunday.generator.ir.emit.externalDiscriminatorFallbackOrNull
import io.outfoxx.sunday.generator.ir.emit.flattenedUnionTypes
import io.outfoxx.sunday.generator.ir.emit.isNoContent
import io.outfoxx.sunday.generator.ir.emit.isNullableParameter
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
import io.outfoxx.sunday.generator.ir.orInvocation
import io.outfoxx.sunday.generator.ir.resolveProblemUris
import io.outfoxx.sunday.generator.kotlin.utils.AssociatedFunctions
import io.outfoxx.sunday.generator.kotlin.utils.FLOW
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_DESERIALIZATION_CONTEXT
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_CREATOR
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_DESERIALIZE
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_DESERIALIZER
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_DESERIALIZER_NONE
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_IGNORE
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_INCLUDE
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_INCLUDE_INCLUDE
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_INCLUDE_NON_EMPTY
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_MAPPING_EXCEPTION
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_PARSER
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_PROPERTY
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_SUBTYPES
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_SUBTYPES_TYPE
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_TYPEINFO
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_TYPEINFO_AS
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_TYPEINFO_AS_EXISTING_PROPERTY
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_TYPEINFO_AS_EXTERNAL_PROPERTY
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_TYPEINFO_ID
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_TYPEINFO_ID_NAME
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_TYPENAME
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_VALUE
import io.outfoxx.sunday.generator.kotlin.utils.KotlinDiscriminatorMappingUnionGenerator
import io.outfoxx.sunday.generator.kotlin.utils.KotlinEnumEntriesResolver
import io.outfoxx.sunday.generator.kotlin.utils.KotlinModelConstraints
import io.outfoxx.sunday.generator.kotlin.utils.KotlinModelDefaults
import io.outfoxx.sunday.generator.kotlin.utils.KotlinNativePayloads
import io.outfoxx.sunday.generator.kotlin.utils.KotlinNativeSchema
import io.outfoxx.sunday.generator.kotlin.utils.KotlinNominalTypes
import io.outfoxx.sunday.generator.kotlin.utils.KotlinOneOfSelection
import io.outfoxx.sunday.generator.kotlin.utils.KotlinProblemLibrary
import io.outfoxx.sunday.generator.kotlin.utils.MEDIA_TYPE
import io.outfoxx.sunday.generator.kotlin.utils.PATCH
import io.outfoxx.sunday.generator.kotlin.utils.PATCH_OP
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_AMQP_BROKER_PROTOCOL_SPEC
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_BROKER_CONSUMER
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_BROKER_CONSUME_SPEC
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_BROKER_DECODE_FAILURE_HANDLER
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_BROKER_DELIVERY
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_BROKER_MESSAGE_CODEC
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_BROKER_PRODUCER
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_BROKER_SEND_SPEC
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_EVENT_SOURCE
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_HTTP_PROBLEM
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_METHOD
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_NULLABLE_OPERATION
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_NULLIFY_SPEC
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_OPERATION
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_OPERATION_SPEC
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_REQUEST
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_RESPONSE
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_STREAMING_BODY
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_STREAMING_OPERATION
import io.outfoxx.sunday.generator.kotlin.utils.TRANSPORT
import io.outfoxx.sunday.generator.kotlin.utils.UPDATE_OP
import io.outfoxx.sunday.generator.kotlin.utils.URI_TEMPLATE
import io.outfoxx.sunday.generator.kotlin.utils.ZALANDO_ABSTRACT_THROWABLE_PROBLEM
import io.outfoxx.sunday.generator.kotlin.utils.ZALANDO_EXCEPTIONAL
import io.outfoxx.sunday.generator.kotlin.utils.ZALANDO_STATUS
import io.outfoxx.sunday.generator.kotlin.utils.ZALANDO_THROWABLE_PROBLEM
import io.outfoxx.sunday.generator.kotlin.utils.addKotlinPatchHelpers
import io.outfoxx.sunday.generator.kotlin.utils.addModelDecodingDefaults
import io.outfoxx.sunday.generator.kotlin.utils.addModelValueEquality
import io.outfoxx.sunday.generator.kotlin.utils.addNativeModelGraphs
import io.outfoxx.sunday.generator.kotlin.utils.addOpenModelProperties
import io.outfoxx.sunday.generator.kotlin.utils.addSundayProblemCreator
import io.outfoxx.sunday.generator.kotlin.utils.addZalandoProblemExtensions
import io.outfoxx.sunday.generator.kotlin.utils.kotlinBindings
import io.outfoxx.sunday.generator.kotlin.utils.kotlinFallbackTypeSpec
import io.outfoxx.sunday.generator.kotlin.utils.kotlinIdentifierName
import io.outfoxx.sunday.generator.kotlin.utils.kotlinIntegerScalarTypeName
import io.outfoxx.sunday.generator.kotlin.utils.kotlinTransport
import io.outfoxx.sunday.generator.kotlin.utils.kotlinTypeName
import io.outfoxx.sunday.generator.kotlin.utils.tolerantEnumTypeSpec
import io.outfoxx.sunday.generator.outputOrigin
import io.outfoxx.sunday.generator.utils.toLowerCamelCase
import io.outfoxx.sunday.generator.utils.toUpperCamelCase
import java.net.URI
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.util.UUID

/**
 * Kotlin/Sunday service generator that reads the durable Sunday IR contract.
 */
class KotlinSundayIrGenerator(
  sourceApi: GeneratedApi,
  private val typeRegistry: KotlinTypeOutputRegistry,
  private val options: KotlinSundayOptions,
) {

  private val api =
    io.outfoxx.sunday.generator.ir
      .GeneratedPlacementResolver(
        sourceApi.placementConfiguration.orInvocation(options.placement),
        generationLanguage = "kotlin",
        generationRole = typeRegistry.generationMode.name.lowercase(),
      ).resolve(sourceApi)
      .resolveProblemUris(options.defaultProblemBaseUri)
      .let {
        it.copy(
          models =
            GeneratedPatchModels.normalizeFields(it.models).let { models ->
              if (typeRegistry.problemLibrary == KotlinProblemLibrary.SUNDAY) {
                io.outfoxx.sunday.generator.ir.GeneratedProblemModels
                  .normalizeFields(models)
              } else {
                models
              }
            },
        )
      }

  private val clientSettingsType = ClassName("io.outfoxx.sunday.security", "ClientSettings")
  private val clientConfigurations by lazy {
    if (options.generateClientConfig) api.clientConfigurations(api.kotlinSundayServices()) else emptyList()
  }

  private val requestTypeVariable = TypeVariableName("TReq")
  private val responseTypeVariable = TypeVariableName("TRes")
  private val transportType = TRANSPORT.parameterizedBy(requestTypeVariable, responseTypeVariable)
  private val kotlinEnumEntries = KotlinEnumEntriesResolver()

  init {
    require(typeRegistry.problemLibrary != KotlinProblemLibrary.QUARKUS) {
      "Kotlin Sunday generator does not support Quarkus HttpProblem. Use -problem-library sunday or zalando."
    }
    require(typeRegistry.generationMode == GenerationMode.Client) {
      "Kotlin/Sunday requires only supports 'Client' generation mode"
    }
  }

  private val defaultMediaTypes = api.orderedDefaultMediaTypes(options.defaultMediaTypes)
  private val apiIndex = GeneratedApiIndex(this.api)
  private val modelProperties = GeneratedModelProperties(apiIndex::modelOrNull)
  private val nominalTypes = GeneratedNominalTypes(apiIndex::modelOrNull)
  private val nominalGenerator by lazy {
    KotlinNominalTypes(
      api.models,
      nominalTypes,
      modelProperties,
      typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations),
      { it.kotlinClassName() },
      { it.kotlinTypeName() },
      typeRegistry.beanValidationTypes.takeIf {
        typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)
      },
    )
  }
  private val discriminatorFallbacks: Map<GeneratedModel, GeneratedDiscriminatorFallback> by lazy {
    buildList {
      api.models.mapNotNullTo(this) { model -> model.discriminatorFallbackOrNull(apiIndex) }
      api.models.forEach { owner ->
        owner.properties.mapNotNullTo(this) { property ->
          property.externalDiscriminatorFallbackOrNull(owner, apiIndex)
        }
      }
    }.associateBy { fallback -> fallback.hierarchy }
  }
  private val discriminatorMappingUnions by lazy {
    KotlinDiscriminatorMappingUnionGenerator(
      api = api,
      apiIndex = apiIndex,
      discriminatorFallbacks = discriminatorFallbacks,
      jacksonAnnotations = typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations),
      typeName = { model -> model.kotlinClassName() },
      isSundayProblem = { typeRegistry.problemLibrary == KotlinProblemLibrary.SUNDAY && it.isProblemModel() },
      commonValidation = { model ->
        typeRegistry.beanValidationTypes.takeIf {
          typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints) &&
            modelProperties.hasUnionCommonRules(model)
        }
      },
    )
  }
  private val requestBodyModels by lazy {
    api
      .services
      .flatMap { service -> service.operations }
      .flatMap { operation ->
        listOfNotNull(operation.requestBody?.type) +
          operation
            .requestBody
            ?.payloads
            .orEmpty()
            .map { payload -> payload.type }
      }.mapNotNull { type -> type.modelOrNull(apiIndex) }
      .toSet()
  }

  private fun GeneratedModel.modelOutputOrigin() =
    outputOrigin(api) { model, category ->
      when {
        model.isProblemModel() -> io.outfoxx.sunday.generator.GeneratedTypeCategory.Problem
        model.kotlinClassName().enclosingClassName() == null -> io.outfoxx.sunday.generator.GeneratedTypeCategory.Model
        else -> category
      }
    }

  /**
   * Generates Kotlin/Sunday service types from IR and registers them in the type registry.
   */
  fun generateServiceTypes() {
    apiIndex.validateSchemaProblemResponses()
    typeRegistry.outputOwnership.current = api.outputOrigin()
    api.models
      .filter { model ->
        model.scope?.service?.let { owner -> api.services.any { it.name == owner } } ?: true
      }.forEach { model ->
        typeRegistry.outputOwnership.bind(model.kotlinClassName(), model.modelOutputOrigin())
      }

    val services = api.kotlinSundayServices()
    services.requireNoUnsupportedPolicies(options.generationContext(GenerationMode.Client), "Kotlin/Sunday")
    val brokerServices = api.kotlinSundayBrokerServices()
    if (options.generateBrokerServices) {
      brokerServices.requireNoUnsupportedPolicies(
        options.generationContext(GenerationMode.Client),
        "Kotlin/Sunday broker",
      )
    }

    generateModelTypes(services + brokerServices)
    generateProblemTypes(services)
    generateClientConfigurations()

    val serviceTypes =
      services.map { service ->
        val servicePackageName = servicePackageName(service)
        val serviceTypeName = ClassName.bestGuess("$servicePackageName.${service.typeSimpleName()}")
        val serviceTypeBuilder = generateServiceType(serviceTypeName, service)

        typeRegistry.outputOwnership.bind(serviceTypeName, service.outputOrigin(api))
        typeRegistry.addServiceType(serviceTypeName, serviceTypeBuilder)
        GeneratedKotlinService(service, serviceTypeName)
      }

    if (options.aggregateServices && serviceTypes.size > 1) {
      if (options.generateClientConfig) clientConfigurations.requireCompatibleAggregate(serviceTypes.map { it.service })
      val aggregateTypeName = aggregateServiceTypeName()
      if (serviceTypes.any { serviceType -> serviceType.typeName == aggregateTypeName }) {
        genError(
          "Cannot generate Kotlin/Sunday aggregate service '$aggregateTypeName' because it matches a generated service",
        )
      }
      typeRegistry.addServiceType(aggregateTypeName, generateAggregateServiceType(aggregateTypeName, serviceTypes))
    }

    val serviceTypeNames = serviceTypes.map { serviceType -> serviceType.typeName.simpleName }.toSet()
    if (options.generateBrokerServices) {
      brokerServices.forEach { service ->
        val servicePackageName = servicePackageName(service)
        val serviceTypeName =
          ClassName.bestGuess("$servicePackageName.${service.brokerTypeSimpleName(serviceTypeNames)}")
        val serviceTypeBuilder = generateBrokerServiceType(serviceTypeName, service)

        typeRegistry.outputOwnership.bind(serviceTypeName, service.outputOrigin(api))
        typeRegistry.addServiceType(serviceTypeName, serviceTypeBuilder)
      }
    }
  }

  private fun GeneratedApi.kotlinSundayServices(): List<GeneratedService> =
    services
      .mapNotNull { service ->
        service
          .copy(operations = service.operations.filter { operation -> operation.isKotlinSundayOperation() })
          .withKotlinSundayBaseUri()
          .takeIf { filtered -> filtered.operations.isNotEmpty() }
      }

  private fun GeneratedOperation.isKotlinSundayOperation(): Boolean =
    method !in asyncApiOperationMethods ||
      (path.startsWith("/") && !hasNonHttpProtocolBinding())

  private fun GeneratedApi.kotlinSundayBrokerServices(): List<GeneratedService> =
    services
      .mapNotNull { service ->
        service
          .copy(operations = service.operations.filter { operation -> operation.isKotlinSundayBrokerOperation() })
          .takeIf { filtered -> filtered.operations.isNotEmpty() }
      }

  private fun GeneratedOperation.isKotlinSundayBrokerOperation(): Boolean =
    method in asyncApiOperationMethods &&
      !path.startsWith("/") &&
      protocol
        ?.bindings
        .orEmpty()
        .any { binding -> binding.protocol.equals("amqp", ignoreCase = true) }

  private fun GeneratedService.withKotlinSundayBaseUri(): GeneratedService =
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

  private val nativePayloads by lazy {
    KotlinNativePayloads(
      api.source,
      modelProperties,
      typeRegistry.beanValidationTypes,
      { it.modelOrNull(apiIndex) },
      { it.kotlinTypeName().withCascadedValidation(it) },
      { it.validationAnnotations(AnnotationSpec.UseSiteTarget.FIELD) },
      typeRegistry::addModelType,
    )
  }

  private fun GeneratedModel.nativeValidationName(): ClassName {
    // Dependency-owned value classes cannot contain generated validation helpers.
    val owner =
      if (target("kotlinClient", "kotlin")?.typeName != null) {
        ClassName(
          target("kotlinClient", "kotlin")?.modelPackageName
            ?: genError("No payload validation package specified"),
          name.toUpperCamelCase(),
        )
      } else {
        kotlinClassName()
      }
    return owner.peerClass("${owner.simpleName}Validation")
  }

  private fun GeneratedTypeRef.commonSchemaOwner(): TypeName {
    val model = modelProperties.declarationModel(this)
    return if (model?.target("kotlinClient", "kotlin")?.typeName != null &&
      modelProperties.hasUnionCommonRules(model)
    ) {
      model.nativeValidationName()
    } else {
      kotlinTypeName()
    }
  }

  private fun generateModelTypes(services: List<GeneratedService>) {
    val models = modelsForGeneration(services)
    if (typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)) {
      models.filter { it.isAliasLike || modelProperties.hasUnionCommonRules(it) }.forEach { model ->
        nativePayloads.register(
          GeneratedTypeRef.named(model.name, scope = model.scope, source = model.source),
          model.nativeValidationName().also { typeRegistry.outputOwnership.bind(it, model.modelOutputOrigin()) },
          shapeType = { it.commonSchemaOwner() },
          commonRules =
            model.target("kotlinClient", "kotlin")?.typeName != null && modelProperties.hasUnionCommonRules(model),
        )
      }
      services
        .flatMap { service ->
          service.operations.flatMap { operation ->
            (
              listOfNotNull(operation.requestBody?.type, operation.primarySuccessResponse()?.type) +
                operation.parameters.map { it.type }
            ).filter { it.kind in setOf(GeneratedTypeRef.Kind.ARRAY, GeneratedTypeRef.Kind.MAP) }
              .map { (it to servicePackageName(service)) to service.outputOrigin(api) }
          }
        }.groupBy({ it.first }, { it.second })
        .entries
        .forEachIndexed { index, (placedReference, origins) ->
          val (reference, placement) = placedReference
          val name = ClassName(placement, "Payload${index + 1}Validation")
          typeRegistry.outputOwnership.bind(
            name,
            api.outputOrigin().copy(ownerUris = origins.flatMap { it.ownerUris }.toSet()),
          )
          nativePayloads.register(reference, name, placement = placement)
        }
    }
    val modelTypes =
      models
        .mapNotNull { model ->
          model.modelType()?.let { type -> model.kotlinClassName() to (model to type) }
        }.toMap()
    addOpenModelProperties(
      modelTypes,
      typeRegistry.options,
      modelProperties,
      options.preserveUnknownFields,
      typeRegistry.beanValidationTypes.takeIf {
        KotlinTypeRegistry.Option.ValidationConstraints in typeRegistry.options
      },
      { model, name, builder ->
        typeRegistry.outputOwnership.bind(name, model.modelOutputOrigin())
        typeRegistry.addModelType(name, builder)
      },
    ) {
      it.kotlinTypeName()
    }
    addModelDecodingDefaults(
      modelTypes,
      typeRegistry.options,
      modelProperties,
      kotlinEnumEntries,
      constructorDefaults = { it.isProblemModel() },
    ) { it.kotlinTypeName() }
    if (typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)) {
      addNativeModelGraphs(modelTypes, modelProperties, typeRegistry.beanValidationTypes) { it.commonSchemaOwner() }
    }
    if (typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)) {
      modelTypes.forEach { (name, entry) ->
        val (model, builder) = entry
        val constructor = builder.build().primaryConstructor
        if (model.kind == GeneratedModel.Kind.OBJECT && constructor != null) {
          builder.addInitializerBlock(
            KotlinNativeSchema.constructor(name, constructor.parameters, typeRegistry.beanValidationTypes),
          )
        }
      }
    }
    if (typeRegistry.problemLibrary == KotlinProblemLibrary.ZALANDO) {
      addZalandoProblemExtensions(modelTypes, modelProperties)
    }
    addKotlinPatchHelpers(
      modelTypes,
      typeRegistry.beanValidationTypes.takeIf {
        KotlinTypeRegistry.Option.ValidationConstraints in typeRegistry.options
      },
      api.models,
      reservedTypes = reservedHelperTypes,
    ) { name, helper, consumers ->
      typeRegistry.outputOwnership.bindShared(name, consumers.map { it.modelOutputOrigin() })
      typeRegistry.addModelType(name, helper)
    }
    val emittedModels =
      models
        .flatMap { model ->
          buildList {
            modelTypes[model.kotlinClassName()]?.let { (_, type) -> add(model.kotlinClassName() to type) }
            model.discriminatorFallbackType()?.let { fallback ->
              typeRegistry.outputOwnership.bind(fallback.first, model.modelOutputOrigin())
              add(fallback)
            }
          }
        }
    if (KotlinTypeRegistry.Option.ModelValueEquality in typeRegistry.options) {
      addModelValueEquality(
        emittedModels
          .filter { (name, _) ->
            modelTypes[name]?.first?.kind?.let { it == GeneratedModel.Kind.OBJECT } ?: true
          }.toMap(),
        models.filter { it.isProblemModel() }.mapTo(mutableSetOf()) { it.kotlinClassName() },
        emittedModels.map { it.first },
      ) { name ->
        modelTypes[name]
          ?.first
          ?.let { model ->
            model.inheritedModelProperties().map { property ->
              PropertySpec
                .builder(
                  property.name.kotlinIdentifierName,
                  property.modelPropertyTypeName(model.patchableProperty(property.wireName)),
                ).build()
            }
          }.orEmpty()
      }
    }
    emittedModels.forEach { (className, typeBuilder) -> typeRegistry.addModelType(className, typeBuilder) }
  }

  private fun GeneratedModel.discriminatorFallbackType(): Pair<ClassName, TypeSpec.Builder>? {
    if (!typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)) {
      return null
    }
    val fallback = discriminatorFallbacks[this] ?: return null
    val hierarchyTypeName = kotlinClassName()
    val fallbackTypeName = ClassName(hierarchyTypeName.packageName, fallback.modelName.toUpperCamelCase())
    val hierarchyIsClass =
      kind == GeneratedModel.Kind.OBJECT &&
        (shouldGenerateClassModel || isProblemModel()) &&
        !isDiscriminatorMappingUnionInterface
    val type =
      fallback.kotlinFallbackTypeSpec(
        fallbackTypeName,
        hierarchyTypeName,
        hierarchyIsClass,
        kind == GeneratedModel.Kind.OBJECT && !isDiscriminatorMappingUnionInterface,
        validation =
          typeRegistry.beanValidationTypes.takeIf {
            typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)
          },
        annotations = { property, target -> property.validationAnnotations(target) },
      ) { property -> property.modelPropertyTypeName() }
    if (typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints) &&
      !(fallback.hierarchy.tolerance ?: fallback.enumModel?.tolerance)
        .allowsUnknown(options.generationContext(GenerationMode.Client, PayloadUse.Request))
    ) {
      type.addAnnotation(typeRegistry.beanValidationTypes.knownVariant())
    }
    return fallbackTypeName to type
  }

  private fun modelsForGeneration(services: List<GeneratedService>): List<GeneratedModel> =
    api.models.filter { model -> model.scope == null } +
      services
        .flatMap { service -> apiIndex.referencedScopedModels(service) }
        .distinct()

  private val reservedHelperTypes by lazy {
    buildList {
      val services = api.kotlinSundayServices()
      // Unreferenced problems may be unplaced; reserving names must not require emitting them.
      addAll(
        api.problems.filter { it.target("kotlinClient", "kotlin")?.modelPackageName != null }.map { it.typeName() },
      )
      services.forEach { service ->
        val packageName = servicePackageName(service)
        add(ClassName(packageName, service.typeSimpleName()))
        clientConfigurations.filter { service.name in it.services }.forEach { add(ClassName(packageName, it.name)) }
      }
      if (options.aggregateServices && services.size > 1) {
        val aggregate = aggregateServiceTypeName()
        add(aggregate)
        clientConfigurations.forEach { add(ClassName(aggregate.packageName, it.name)) }
      }
      if (options.generateBrokerServices) {
        val serviceNames = services.map { it.typeSimpleName() }.toSet()
        api.kotlinSundayBrokerServices().forEach {
          add(ClassName(servicePackageName(it), it.brokerTypeSimpleName(serviceNames)))
        }
      }
    }
  }

  private fun generateProblemTypes(services: List<GeneratedService>) {
    val referencedProblems =
      services
        .flatMap { service -> service.referencedProblems(apiIndex) }
        .distinctBy { problem -> problem.typeUri }

    (if (api.services.isEmpty()) api.problems else referencedProblems).distinctBy { it.typeUri }.forEach { problem ->
      typeRegistry.outputOwnership.bind(problem.typeName(), problem.outputOrigin(api))
      typeRegistry.addModelType(problem.typeName(), problem.problemType())
    }
  }

  private fun GeneratedService.typeSimpleName(): String {
    val servicePrefix = servicePrefix()

    return "${servicePrefix.kotlinTypeName}${options.serviceSuffix}"
  }

  private fun GeneratedService.brokerTypeSimpleName(serviceTypeNames: Set<String>): String {
    val servicePrefix =
      servicePrefix()
        .ifBlank {
          api.name
            .removeSuffix(" API")
            .split(Regex("\\s+"))
            .joinToString("") { it.toUpperCamelCase() }
        }

    val brokerName = "${servicePrefix.kotlinTypeName}Broker"
    return brokerName.takeUnless { it in serviceTypeNames } ?: "${servicePrefix.kotlinTypeName}AmqpBroker"
  }

  private fun GeneratedService.servicePrefix(): String {
    val defaultUngroupedName =
      api.name
        .removeSuffix(" API")
        .split(Regex("\\s+"))
        .joinToString("") { it.toUpperCamelCase() } + "Service"

    return when {
      group != null -> group
      name == defaultUngroupedName -> ""
      name.endsWith("Service") -> name.removeSuffix("Service")
      else -> name
    }
  }

  private fun servicePackageName(service: GeneratedService? = null): String =
    service?.target("kotlinClient", "kotlin")?.packageName
      ?: api.target("kotlinClient", "kotlin")?.packageName?.takeIf { service == null }
      ?: genError("No service package specified, one must be specified via options or in source IR")

  private fun aggregateServiceTypeName(): ClassName {
    val servicePackageName = servicePackageName()
    val serviceName = (options.aggregateServiceName ?: options.serviceSuffix).ifBlank { "API" }
    return ClassName.bestGuess("$servicePackageName.$serviceName")
  }

  private fun generateAggregateServiceType(
    aggregateTypeName: ClassName,
    services: List<GeneratedKotlinService>,
  ): TypeSpec.Builder {
    val mediaSelection = services.aggregateMediaSelection()
    val names = NameAllocator()
    val serviceProperties =
      services.map { service ->
        val proposedName = service.service.aggregatePropertyName()
        AggregateServiceProperty(service.typeName, names.newName(proposedName, service))
      }

    val constructorBuilder =
      FunSpec
        .constructorBuilder()
        .addParameter("transport", transportType)
        .addParameter(
          ParameterSpec
            .builder("defaultContentTypes", LIST.parameterizedBy(MEDIA_TYPE))
            .defaultValue("%L", mediaTypesArray(mediaSelection.contentTypes))
            .build(),
        ).addParameter(
          ParameterSpec
            .builder("defaultAcceptTypes", LIST.parameterizedBy(MEDIA_TYPE))
            .defaultValue("%L", mediaTypesArray(mediaSelection.acceptTypes))
            .build(),
        )

    if (options.generateClientConfig) {
      constructorBuilder.addAnnotation(JvmOverloads::class)
      constructorBuilder.addParameter(
        ParameterSpec.builder("clientSettings", clientSettingsType.copy(nullable = true)).defaultValue("null").build(),
      )
    }

    val initBlock =
      CodeBlock
        .builder()
        .addStatement("this.transport = transport")
        .addStatement("this.defaultContentTypes = defaultContentTypes")
        .addStatement("this.defaultAcceptTypes = defaultAcceptTypes")

    serviceProperties.forEach { serviceProperty ->
      initBlock.addStatement(
        "this.%N = %T(transport = transport, defaultContentTypes = defaultContentTypes, " +
          "defaultAcceptTypes = defaultAcceptTypes" +
          (if (options.generateClientConfig) ", clientSettings = clientSettings" else "") + ")",
        serviceProperty.name,
        serviceProperty.typeName,
      )
    }

    return TypeSpec
      .classBuilder(aggregateTypeName)
      .addTypeVariable(requestTypeVariable)
      .addTypeVariable(responseTypeVariable)
      .primaryConstructor(constructorBuilder.build())
      .addProperty(PropertySpec.builder("transport", transportType, KModifier.PUBLIC).build())
      .addProperty(
        PropertySpec
          .builder(
            "defaultContentTypes",
            LIST.parameterizedBy(MEDIA_TYPE),
            KModifier.PUBLIC,
          ).build(),
      ).addProperty(
        PropertySpec
          .builder(
            "defaultAcceptTypes",
            LIST.parameterizedBy(MEDIA_TYPE),
            KModifier.PUBLIC,
          ).build(),
      ).apply {
        serviceProperties.forEach { serviceProperty ->
          addProperty(
            PropertySpec
              .builder(
                serviceProperty.name,
                serviceProperty.typeName.parameterizedBy(requestTypeVariable, responseTypeVariable),
                KModifier.PUBLIC,
              ).build(),
          )
        }
        if (options.generateClientConfig) {
          tag(
            AssociatedFunctions::class,
            AssociatedFunctions(
              clientFactoryFunctions(
                services.first().service,
                aggregateTypeName,
                services.map {
                  it.service
                },
                mediaSelection,
              ),
            ),
          )
        }
      }.addInitializerBlock(initBlock.build())
  }

  private fun GeneratedService.aggregatePropertyName(): String =
    typeSimpleName()
      .removeSuffix(options.serviceSuffix)
      .ifBlank { name.removeSuffix("Service") }
      .toLowerCamelCase()
      .kotlinIdentifierName

  private fun List<GeneratedKotlinService>.aggregateMediaSelection(): GeneratedMediaSelection {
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

  private data class GeneratedKotlinService(
    val service: GeneratedService,
    val typeName: ClassName,
  )

  private data class AggregateServiceProperty(
    val typeName: ClassName,
    val name: String,
  )

  private fun GeneratedParameter.clientConfigStringCode(): CodeBlock =
    if (type.kotlinTypeName().copy(nullable = false) == STRING) {
      CodeBlock.of("%N", name.kotlinIdentifierName)
    } else {
      CodeBlock.of("%N.toString()", name.kotlinIdentifierName)
    }

  private fun generateClientConfigurations() {
    val services = api.kotlinSundayServices()
    clientConfigurations
      .flatMap { plan ->
        val packages =
          services.filter { it.name in plan.services }.map { servicePackageName(it) } +
            if (options.aggregateServices &&
              services.size > 1
            ) {
              listOf(aggregateServiceTypeName().packageName)
            } else {
              emptyList()
            }
        packages.distinct().map { plan to it }
      }.forEach { (plan, packageName) ->
        val typeName = ClassName(packageName, plan.name)
        val type = TypeSpec.classBuilder(typeName).addKdoc("Server variables for %L.\n", plan.name)
        val constructor = FunSpec.constructorBuilder()
        plan.variables.forEach { variable ->
          val variableType = variable.type.kotlinTypeName().copy(nullable = false)
          val parameter =
            ParameterSpec
              .builder(variable.name.kotlinIdentifierName, variableType)
              .apply {
                variable.defaultValue?.let { defaultValue("%L", variable.baseUriDefaultValueCode(it, variableType)) }
              }.build()
          constructor.addParameter(parameter)
          type.addProperty(
            PropertySpec
              .builder(parameter.name, parameter.type)
              .initializer("%N", parameter.name)
              .addKdoc(
                "%L\n",
                variable.documentation?.description
                  ?: "Server variable ${variable.serializationName ?: variable.name}.",
              ).build(),
          )
          variable.allowedValues?.let { values ->
            type.addInitializerBlock(
              CodeBlock.of(
                "require(%L in listOf(%L)) { %S }\n",
                variable.clientConfigStringCode(),
                values.map { CodeBlock.of("%S", it.toString()) }.joinToCode(),
                "Invalid server variable '${variable.name}'",
              ),
            )
          }
        }
        val uri = ClassName("java.net", "URI")
        if (plan.requiresDocumentBaseUri) {
          constructor.addParameter("documentBaseURL", uri)
          type.addProperty(
            PropertySpec
              .builder(
                "documentBaseURL",
                uri,
              ).initializer(
                "documentBaseURL",
              ).addKdoc("HTTP retrieval location for resolving a relative server URL.\n")
              .build(),
          )
        }
        type.primaryConstructor(constructor.build())
        val variables =
          plan.variables
            .map {
              CodeBlock.of("%S to %L", it.serializationName ?: it.name, it.clientConfigStringCode())
            }.joinToCode()
        val documentBase =
          when {
            plan.requiresDocumentBaseUri -> CodeBlock.of("documentBaseURL")
            plan.documentBaseUri != null -> CodeBlock.of("%T(%S)", uri, plan.documentBaseUri)
            else -> CodeBlock.of("null")
          }
        type.addFunction(
          FunSpec
            .builder(
              "baseURL",
            ).returns(uri)
            .addKdoc("Resolves the server endpoint without constructing a transport.\n")
            .addStatement(
              "return %T.serverURL(%S, mapOf(%L), %L)",
              clientSettingsType,
              plan.server.url,
              variables,
              documentBase,
            ).build(),
        )
        val owners =
          services.filter {
            it.name in plan.services &&
              (
                servicePackageName(it) == packageName ||
                  (
                    options.aggregateServices &&
                      services.size > 1 &&
                      aggregateServiceTypeName().packageName == packageName
                  )
              )
          }
        typeRegistry.outputOwnership.within(api.copy(services = owners).outputOrigin()) {
          typeRegistry.addServiceType(typeName, type)
        }
      }
  }

  private fun clientFactoryFunctions(
    service: GeneratedService,
    serviceType: ClassName,
    services: List<GeneratedService> = listOf(service),
    media: GeneratedMediaSelection = service.defaultMediaSelection(defaultMediaTypes),
  ): List<FunSpec> {
    val plans = clientConfigurations.filter { plan -> services.all { it.name in plan.services } }
    if (plans.isEmpty()) return emptyList()
    val profiles = api.clientFactoryProfiles(services, options.profile)
    val security = profiles.associateWith { api.clientFactorySecurity(services, it, plans.map { plan -> plan.server }) }
    val schemes =
      security.values
        .flatMap { it.values.flatten() }
        .flatMap { it.schemes.values }
        .distinctBy { it.name }
    require(schemes.map { it.name.kotlinIdentifierName }.distinct().size == schemes.size) {
      "Client credential field name collision"
    }
    val credentialsType = ClassName(serviceType.packageName, serviceType.simpleName + "Credentials")
    val credentials =
      TypeSpec
        .classBuilder(
          credentialsType,
        ).addKdoc(
          "Scheme credentials for %L. Each operation requires one complete alternative.\n",
          serviceType.simpleName,
        )
    val constructor = FunSpec.constructorBuilder()
    schemes.forEach { scheme ->
      val family =
        when (scheme.type) {
          "apiKey" -> "ApiKey"
          "oauth2", "openIdConnect" -> "OAuth"
          "http" -> if (scheme.scheme.equals("basic", true)) "Basic" else "Bearer"
          else -> null
        }
      val type =
        (
          family?.let { ClassName("io.outfoxx.sunday.security", "Credentials", it) }
            ?: ClassName("io.outfoxx.sunday.security", "ProviderCredentials")
        ).copy(nullable = true)
      val name = scheme.name.kotlinIdentifierName
      constructor.addParameter(ParameterSpec.builder(name, type).defaultValue("null").build())
      credentials.addProperty(
        PropertySpec
          .builder(name, type)
          .initializer("%N", name)
          .addKdoc("Credentials for %L.\n", scheme.name)
          .build(),
      )
    }
    credentials.primaryConstructor(constructor.build())
    typeRegistry.addServiceType(credentialsType, credentials)
    val credentialsBase = ClassName("io.outfoxx.sunday.security", "Credentials")
    val bindingsType = ClassName("io.outfoxx.sunday.security", "SecurityBinding")
    val alternativesType = MAP.parameterizedBy(STRING, LIST.parameterizedBy(LIST.parameterizedBy(bindingsType)))
    val alternativeType = ClassName(serviceType.packageName, serviceType.simpleName + "SecurityAlternative")
    val alternatives = security.values.clientFactoryAlternatives()
    val alternative =
      TypeSpec
        .enumBuilder(alternativeType)
        .addKdoc("Complete security alternatives, including each scheme's required scopes.\n")
    val matches =
      FunSpec
        .builder("matches")
        .addModifiers(KModifier.INTERNAL)
        .addParameter("bindings", LIST.parameterizedBy(bindingsType))
        .returns(BOOLEAN)
        .addCode("return when (this) {\n⇥")
    alternatives.forEach { choice ->
      alternative.addEnumConstant(choice.name)
      val requirement =
        choice.requirement.permissions
          .map { (scheme, scopes) ->
            CodeBlock.of("%S to setOf(%L)", scheme, scopes.map { CodeBlock.of("%S", it) }.joinToCode())
          }.joinToCode()
      matches.addCode(
        "%N -> bindings.associate { it.scheme to it.scopes } == mapOf<String, Set<String>>(%L)\n",
        choice.name,
        requirement,
      )
    }
    matches.addCode("⇤}\n")
    alternative.addFunction(matches.build())
    typeRegistry.addServiceType(alternativeType, alternative)

    return plans.map { plan ->
      val selectedSecurity = profiles.associateWith { api.clientFactorySecurity(services, it, plan.server) }
      val builder =
        FunSpec
          .builder("create" + serviceType.simpleName)
          .addKdoc(
            "Creates %L using the application's chosen transport. The caller owns its lifecycle.\n",
            serviceType.simpleName,
          ).addTypeVariable(requestTypeVariable)
          .addTypeVariable(responseTypeVariable)
          .returns(serviceType.parameterizedBy(requestTypeVariable, responseTypeVariable))
          .addParameter("config", ClassName(serviceType.packageName, plan.name))
          .addParameter(
            "transportFactory",
            LambdaTypeName.get(parameters = arrayOf(clientSettingsType), returnType = transportType),
          ).addParameter(
            ParameterSpec.builder("credentials", credentialsType).defaultValue("%T()", credentialsType).build(),
          ).addParameter(
            ParameterSpec
              .builder("securityProfile", STRING.copy(nullable = true))
              .defaultValue(
                "%L",
                (plan.server.securityProfile ?: options.profile)?.let {
                  CodeBlock.of(
                    "%S",
                    it,
                  )
                } ?: CodeBlock.of("null"),
              ).build(),
          ).addParameter(
            ParameterSpec
              .builder(
                "securitySelection",
                MAP.parameterizedBy(STRING, alternativeType),
              ).defaultValue("emptyMap()")
              .build(),
          ).addParameter(
            ParameterSpec
              .builder(
                "defaultContentTypes",
                LIST.parameterizedBy(MEDIA_TYPE),
              ).defaultValue("%L", mediaTypesArray(media.contentTypes))
              .build(),
          ).addParameter(
            ParameterSpec
              .builder(
                "defaultAcceptTypes",
                LIST.parameterizedBy(MEDIA_TYPE),
              ).defaultValue("%L", mediaTypesArray(media.acceptTypes))
              .build(),
          ).addStatement("val supplied = mutableMapOf<String, %T>()", credentialsBase)
      schemes.forEach { scheme ->
        builder.addStatement("credentials.%N?.let { supplied[%S] = it }", scheme.name.kotlinIdentifierName, scheme.name)
      }
      builder.addCode("val alternatives: %T = when (securityProfile) {\n", alternativesType).addCode("⇥")
      selectedSecurity.forEach { (profile, operations) ->
        builder.addCode("%L -> mapOf(\n", profile?.let { CodeBlock.of("%S", it) } ?: CodeBlock.of("null")).addCode("⇥")
        operations.forEach { (id, choices) ->
          builder.addCode("%S to listOf(%L),\n", id, choices.map { it.kotlinBindings(profile) }.joinToCode())
        }
        builder.addCode("⇤").addCode(")\n")
      }
      builder.addStatement("else -> error(%S)", "Unknown client security profile").addCode("⇤").addCode("}\n")
      builder
        .addStatement(
          "require(securitySelection.keys.all { it in alternatives }) { %S }",
          "Unknown operation in security selection",
        ).addStatement(
          "val selectedAlternatives = alternatives.mapValues { (operation, choices) -> choices.filter { securitySelection[operation]?.matches(it) ?: true } }",
        ).addStatement(
          "val settings = %T.resolve(config.baseURL(), selectedAlternatives, supplied)",
          clientSettingsType,
        ).addStatement("val transport = transportFactory(settings)")
        .addStatement("return %T(transport, defaultContentTypes, defaultAcceptTypes, settings)", serviceType)
      builder.build()
    }
  }

  private fun generateServiceType(
    serviceTypeName: ClassName,
    service: GeneratedService,
  ): TypeSpec.Builder {
    return typeRegistry.outputOwnership.within(service.outputOrigin(api)) {
      val mediaSelection = service.defaultMediaSelection(defaultMediaTypes)
      val serviceTypeBuilder = TypeSpec.classBuilder(serviceTypeName)
      val constructorBuilder =
        FunSpec
          .constructorBuilder()
          .addParameter("transport", transportType)

      constructorBuilder
        .addParameter(
          ParameterSpec
            .builder("defaultContentTypes", LIST.parameterizedBy(MEDIA_TYPE))
            .defaultValue("%L", mediaTypesArray(mediaSelection.contentTypes))
            .build(),
        ).addParameter(
          ParameterSpec
            .builder("defaultAcceptTypes", LIST.parameterizedBy(MEDIA_TYPE))
            .defaultValue("%L", mediaTypesArray(mediaSelection.acceptTypes))
            .build(),
        )

      if (options.generateClientConfig) {
        constructorBuilder.addAnnotation(JvmOverloads::class)
        constructorBuilder.addParameter(
          ParameterSpec
            .builder(
              "clientSettings",
              clientSettingsType.copy(nullable = true),
            ).defaultValue("null")
            .build(),
        )
        serviceTypeBuilder.addProperty(
          PropertySpec
            .builder(
              "clientSettings",
              clientSettingsType.copy(nullable = true),
              KModifier.PRIVATE,
            ).initializer("clientSettings")
            .build(),
        )
        serviceTypeBuilder.tag(
          AssociatedFunctions::class,
          AssociatedFunctions(clientFactoryFunctions(service, serviceTypeName)),
        )
      }
      val referencedProblems = service.referencedProblems(apiIndex)
      (if (api.services.isEmpty()) api.problems else referencedProblems).distinctBy { it.typeUri }.forEach { problem ->
        constructorBuilder.addStatement(
          "transport.registerProblem(%S, %T::class)",
          problem.resolvedTypeUri(options.defaultProblemBaseUri),
          problem.typeName(),
        )
      }

      service.referencedSchemaProblems(apiIndex).forEach { (uri, model) ->
        constructorBuilder.addStatement("transport.registerProblem(%S, %T::class)", uri, model.kotlinClassName())
      }

      serviceTypeBuilder
        .addTypeVariable(requestTypeVariable)
        .addTypeVariable(responseTypeVariable)
        .primaryConstructor(
          constructorBuilder.build(),
        ).addProperty(
          PropertySpec
            .builder("transport", transportType, KModifier.PUBLIC)
            .initializer("transport")
            .build(),
        ).addProperty(
          PropertySpec
            .builder("defaultContentTypes", LIST.parameterizedBy(MEDIA_TYPE), KModifier.PUBLIC)
            .initializer("defaultContentTypes")
            .build(),
        ).addProperty(
          PropertySpec
            .builder("defaultAcceptTypes", LIST.parameterizedBy(MEDIA_TYPE), KModifier.PUBLIC)
            .initializer("defaultAcceptTypes")
            .build(),
        )

      service.baseURLCompanionType()?.let(serviceTypeBuilder::addType)

      service.operations
        .forEach { operation ->
          val operationParameters = operation.operationParameters()
          serviceTypeBuilder.addFunction(
            generateOperation(
              operation,
              servicePackageName(service),
              operationParameters,
              api
                .clientConstructorSecurity(
                  service,
                  operation,
                  options.generationContext(GenerationMode.Client),
                  options.generateClientConfig,
                ).kotlinTransport(options.profile)
                .let { legacy ->
                  if (!options.generateClientConfig) {
                    legacy
                  } else {
                    CodeBlock.of(
                      "(if (clientSettings != null) this.transport.%M(clientSettings.bindings.getValue(%S)) else %L)",
                      MemberName("io.outfoxx.sunday", "withSecurity", isExtension = true),
                      operation.id,
                      legacy,
                    )
                  }
                },
            ),
          )
        }

      return serviceTypeBuilder
    }
  }

  private fun generateBrokerServiceType(
    serviceTypeName: ClassName,
    service: GeneratedService,
  ): TypeSpec.Builder {
    val hasPublishOperations = service.operations.any { operation -> operation.method == "PUBLISH" }
    val hasSubscribeOperations = service.operations.any { operation -> operation.method == "SUBSCRIBE" }
    val constructorBuilder = FunSpec.constructorBuilder()

    if (hasPublishOperations) {
      constructorBuilder.addParameter("producer", SUNDAY_BROKER_PRODUCER)
    }
    if (hasSubscribeOperations) {
      constructorBuilder.addParameter("consumer", SUNDAY_BROKER_CONSUMER)
    }
    constructorBuilder.addParameter(
      ParameterSpec
        .builder("codec", SUNDAY_BROKER_MESSAGE_CODEC)
        .defaultValue("%T()", SUNDAY_BROKER_MESSAGE_CODEC)
        .build(),
    )
    if (hasSubscribeOperations) {
      constructorBuilder.addParameter(
        ParameterSpec
          .builder("onDecodeFailure", SUNDAY_BROKER_DECODE_FAILURE_HANDLER)
          .defaultValue("%T.Rethrow", SUNDAY_BROKER_DECODE_FAILURE_HANDLER)
          .build(),
      )
    }

    val serviceTypeBuilder =
      TypeSpec
        .classBuilder(serviceTypeName)
        .primaryConstructor(constructorBuilder.build())

    if (hasPublishOperations) {
      serviceTypeBuilder.addProperty(
        PropertySpec
          .builder("producer", SUNDAY_BROKER_PRODUCER, KModifier.PRIVATE)
          .initializer("producer")
          .build(),
      )
    }
    if (hasSubscribeOperations) {
      serviceTypeBuilder.addProperty(
        PropertySpec
          .builder("consumer", SUNDAY_BROKER_CONSUMER, KModifier.PRIVATE)
          .initializer("consumer")
          .build(),
      )
      serviceTypeBuilder.addProperty(
        PropertySpec
          .builder("onDecodeFailure", SUNDAY_BROKER_DECODE_FAILURE_HANDLER, KModifier.PRIVATE)
          .initializer("onDecodeFailure")
          .build(),
      )
    }
    serviceTypeBuilder.addProperty(
      PropertySpec
        .builder("codec", SUNDAY_BROKER_MESSAGE_CODEC, KModifier.PRIVATE)
        .initializer("codec")
        .build(),
    )

    serviceTypeBuilder.addType(generateBrokerSpecsType(serviceTypeName.nestedClass("Specs"), service))

    service.operations.forEach { operation ->
      serviceTypeBuilder.addFunction(operation.brokerOperationFunction(serviceTypeName.nestedClass("Specs")))
    }

    return serviceTypeBuilder
  }

  private fun generateBrokerSpecsType(
    specsTypeName: ClassName,
    service: GeneratedService,
  ): TypeSpec =
    TypeSpec
      .objectBuilder(specsTypeName)
      .apply {
        service.operations.forEach { operation ->
          addProperty(operation.brokerSpecProperty())
        }
      }.build()

  private fun GeneratedOperation.brokerSpecProperty(): PropertySpec {
    val specType =
      when (method) {
        "PUBLISH" -> SUNDAY_BROKER_SEND_SPEC
        "SUBSCRIBE" -> SUNDAY_BROKER_CONSUME_SPEC
        else -> genError("Unsupported broker operation method '$method' for operation '$id'")
      }

    return PropertySpec
      .builder(id.kotlinIdentifierName, specType, KModifier.PUBLIC)
      .initializer("%L", brokerSpecCode(specType))
      .build()
  }

  private fun GeneratedOperation.brokerSpecCode(specType: ClassName): CodeBlock =
    CodeBlock
      .builder()
      .add("%T(⇥\n", specType)
      .add("id = %S,\n", id)
      .add("channel = %S,\n", path)
      .add("contentType = %S,\n", brokerContentType())
      .add("protocol = %L", amqpProtocolSpecCode())
      .add("⇤\n)")
      .build()

  private fun GeneratedOperation.brokerContentType(): String =
    when (method) {
      "PUBLISH" -> requestBody?.mediaTypes?.firstOrNull()
      "SUBSCRIBE" -> primarySuccessResponse()?.mediaTypes?.firstOrNull()
      else -> null
    } ?: "application/json"

  private fun GeneratedOperation.amqpProtocolSpecCode(): CodeBlock {
    val binding = amqpProtocolBinding()
    val values = binding?.values.orEmpty()
    val exchange = values.mapValue("exchange")
    val queue = values.mapValue("queue")
    val routingKeys =
      values.stringList("routingKeys") +
        listOfNotNull(values.stringValue("routingKey"))

    return CodeBlock
      .builder()
      .add("%T(⇥\n", SUNDAY_AMQP_BROKER_PROTOCOL_SPEC)
      .add("exchange = %L,\n", (exchange?.stringValue("name") ?: values.stringValue("exchange")).stringLiteral())
      .add("exchangeType = %L,\n", exchange?.stringValue("type").stringLiteral())
      .add("queue = %L,\n", (queue?.stringValue("name") ?: values.stringValue("queue")).stringLiteral())
      .add("routingKeys = %L,\n", routingKeys.stringListLiteral())
      .add(
        "defaultRoutingKey = %L,\n",
        (values.stringValue("defaultRoutingKey") ?: values.stringValue("routingKey")).stringLiteral(),
      ).add(
        "durable = %L,\n",
        (values.booleanValue("durable") ?: exchange?.booleanValue("durable") ?: queue?.booleanValue("durable"))
          .booleanLiteral(),
      ).add(
        "autoDelete = %L,\n",
        (values.booleanValue("autoDelete") ?: exchange?.booleanValue("autoDelete") ?: queue?.booleanValue("autoDelete"))
          .booleanLiteral(),
      ).add("deadLetterExchange = %L,\n", values.stringValue("deadLetterExchange").stringLiteral())
      .add("deadLetterRoutingKey = %L", values.stringValue("deadLetterRoutingKey").stringLiteral())
      .add("⇤\n)")
      .build()
  }

  private fun GeneratedOperation.amqpProtocolBinding(): GeneratedProtocolBinding? =
    protocol
      ?.bindings
      .orEmpty()
      .firstOrNull { binding -> binding.protocol.equals("amqp", ignoreCase = true) }

  private fun GeneratedOperation.brokerOperationFunction(specsTypeName: ClassName): FunSpec =
    when (method) {
      "PUBLISH" -> brokerPublishFunction(specsTypeName)
      "SUBSCRIBE" -> brokerSubscribeFunction(specsTypeName)
      else -> genError("Unsupported broker operation method '$method' for operation '$id'")
    }

  private fun GeneratedOperation.brokerPublishFunction(specsTypeName: ClassName): FunSpec {
    val requestBody = requestBody ?: genError("Broker publish operation '$id' has no request body")

    return FunSpec
      .builder(id.kotlinIdentifierName)
      .addModifiers(KModifier.PUBLIC, KModifier.SUSPEND)
      .addParameter("body", requestBody.kotlinTypeName())
      .addParameter(
        ParameterSpec
          .builder("routingKey", STRING.copy(nullable = true))
          .defaultValue("null")
          .build(),
      ).returns(UNIT)
      .addCode(
        CodeBlock
          .builder()
          .apply {
            if (KotlinTypeRegistry.Option.ValidationConstraints in typeRegistry.options) {
              val view = nativePayloads.name(requestBody.type, specsTypeName.packageName)
              if (view == null) {
                addStatement("%T.request(body)", typeRegistry.beanValidationTypes.modelValidation)
              } else {
                addStatement("%T.request(body, %T::class.java)", typeRegistry.beanValidationTypes.modelValidation, view)
              }
            }
          }.add("return this.producer.send(⇥\n")
          .add("%T.%N,\n", specsTypeName, id.kotlinIdentifierName)
          .add(
            "this.codec.encode(body, contentType = %S, routingKey = routingKey)",
            brokerContentType(),
          ).add("⇤\n)\n")
          .build(),
      ).build()
  }

  private fun GeneratedOperation.brokerSubscribeFunction(specsTypeName: ClassName): FunSpec {
    val responseType =
      primarySuccessResponse()
        ?.type
        ?.kotlinTypeName()
        ?: genError("Broker subscribe operation '$id' has no response body")
    val deliveryType = SUNDAY_BROKER_DELIVERY.parameterizedBy(responseType)

    return FunSpec
      .builder(id.kotlinIdentifierName)
      .addModifiers(KModifier.PUBLIC)
      .returns(FLOW.parameterizedBy(deliveryType))
      .addCode(
        CodeBlock
          .builder()
          .add("return this.consumer.consume(%T.%N)\n", specsTypeName, id.kotlinIdentifierName)
          .add("  .%M(⇥\n", BROKER_DECODE_DELIVERIES)
          .add("%T.%N,\n", specsTypeName, id.kotlinIdentifierName)
          .add(
            "%M<%T>(),\n",
            TYPE_OF,
            responseType,
          ).add("this.codec,\n")
          .add("this.onDecodeFailure,⇤\n")
          .add("  )\n")
          .build(),
      ).build()
  }

  private fun Map<*, *>.mapValue(name: String): Map<*, *>? = this[name] as? Map<*, *>

  private fun Map<*, *>.stringValue(name: String): String? = this[name] as? String

  private fun Map<*, *>.booleanValue(name: String): Boolean? = this[name] as? Boolean

  private fun Map<*, *>.stringList(name: String): List<String> =
    (this[name] as? List<*>)
      .orEmpty()
      .filterIsInstance<String>()

  private fun String?.stringLiteral(): CodeBlock =
    this?.let { value -> CodeBlock.of("%S", value) } ?: CodeBlock.of("null")

  private fun Boolean?.booleanLiteral(): CodeBlock =
    this?.let { value -> CodeBlock.of("%L", value) } ?: CodeBlock.of("null")

  private fun List<String>.stringListLiteral(): CodeBlock =
    map { value -> CodeBlock.of("%S", value) }
      .joinToCode(prefix = "listOf(", separator = ", ", suffix = ")")

  private fun GeneratedModel.modelType(): TypeSpec.Builder? {
    return typeRegistry.outputOwnership.within(modelOutputOrigin()) {
      if (target("kotlinClient", "kotlin")?.typeName != null) return null
      return nominalGenerator.generate(this) ?: when (kind) {
        GeneratedModel.Kind.ENUM ->
          enumTypeSpec()

        GeneratedModel.Kind.OBJECT ->
          objectTypeSpec()

        GeneratedModel.Kind.UNION -> objectUnionTypeSpecOrNull()

        else -> null
      }
    }
  }

  private fun GeneratedModel.enumTypeSpec(): TypeSpec.Builder {
    val entries = kotlinEnumEntries.entries(this)
    val customWireValues = entries.any { entry -> entry.name != entry.value }
    val jacksonAnnotations = typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)

    if (unknownValue != null) {
      return tolerantEnumTypeSpec(
        kotlinClassName(),
        entries,
        jacksonAnnotations,
        fallbackValidation =
          typeRegistry.beanValidationTypes.knownVariant().takeIf {
            typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints) &&
              !tolerance.allowsUnknown(options.generationContext(GenerationMode.Client, PayloadUse.Request))
          },
      )
    }

    return TypeSpec
      .enumBuilder(kotlinClassName())
      .addModifiers(KModifier.PUBLIC)
      .apply {
        if (customWireValues) {
          primaryConstructor(
            FunSpec
              .constructorBuilder()
              .addParameter("wireValue", STRING)
              .build(),
          )
          addProperty(
            PropertySpec
              .builder("wireValue", STRING, KModifier.PRIVATE)
              .initializer("wireValue")
              .build(),
          )
          val toStringFunction =
            FunSpec
              .builder("toString")
              .addModifiers(KModifier.PUBLIC, KModifier.OVERRIDE)
              .returns(STRING)
              .addStatement("return wireValue")
          if (jacksonAnnotations) {
            toStringFunction.addAnnotation(JACKSON_JSON_VALUE)
          }
          addFunction(toStringFunction.build())
          if (jacksonAnnotations) {
            addType(jsonCreatorCompanionType())
          }
        }

        entries.forEach { entry ->
          if (customWireValues) {
            addEnumConstant(
              entry.name,
              TypeSpec
                .anonymousClassBuilder()
                .addSuperclassConstructorParameter("%S", entry.value)
                .build(),
            )
          } else {
            addEnumConstant(entry.name)
          }
        }
      }
  }

  private fun GeneratedModel.jsonCreatorCompanionType(): TypeSpec =
    TypeSpec
      .companionObjectBuilder()
      .addFunction(
        FunSpec
          .builder("fromValue")
          .addAnnotation(JACKSON_JSON_CREATOR)
          .addAnnotation(ClassName("kotlin.jvm", "JvmStatic"))
          .addParameter("rawValue", STRING)
          .returns(kotlinClassName())
          .beginControlFlow("for (entry in entries)")
          .beginControlFlow("if (entry.wireValue == rawValue)")
          .addStatement("return entry")
          .endControlFlow()
          .endControlFlow()
          .addStatement(
            "throw %T(%S + rawValue)",
            IllegalArgumentException::class.asTypeName(),
            "Unknown ${name.toUpperCamelCase()} value: ",
          ).build(),
      ).build()

  private fun GeneratedModel.discriminatorMappingUnionTypeSpecOrNull(): TypeSpec.Builder? =
    discriminatorMappingUnions.generateOrNull(this, directUnionSupertypes()) { model ->
      addJacksonPolymorphism(model)
    }

  private fun GeneratedModel.objectTypeSpec(): TypeSpec.Builder {
    discriminatorMappingUnionTypeSpecOrNull()?.let { return it }

    val inheritedProperties = inheritedModelProperties()
    val directUnionSupertypes = directUnionSupertypes()
    val inheritedMappingUnionSupertypes = inheritedDiscriminatorMappingUnionSupertypes
    // Throwable subclasses retain parent storage and constructor arguments even when they also implement a union.
    val flattensInheritedProperties =
      !isProblemModel() && (directUnionSupertypes.isNotEmpty() || inheritedMappingUnionSupertypes.isNotEmpty())
    val localProperties = localModelProperties(inheritedProperties, allowOverrides = flattensInheritedProperties)
    val effectiveInheritedProperties = inheritedProperties.withoutOverridesFrom(localProperties)
    val hasClassParent =
      inherits.any { inherited ->
        inherited.modelOrNull(apiIndex)?.isDiscriminatorMappingUnionInterface != true
      }
    val classInheritedProperties = effectiveInheritedProperties.takeIf { hasClassParent }.orEmpty()
    val classLocalProperties =
      if (hasClassParent) {
        localProperties
      } else {
        effectiveInheritedProperties + localProperties
      }

    if (isProblemModel()) {
      return classTypeSpec(classInheritedProperties, classLocalProperties)
    }
    if (shouldGenerateClassModel && flattensInheritedProperties && !hasDiscriminatorFallbackSubclass) {
      return dataClassTypeSpec(effectiveInheritedProperties + localProperties)
    }
    if (shouldGenerateDataClassModel && localProperties.isNotEmpty()) {
      return dataClassTypeSpec(localProperties)
    }
    if (shouldGenerateClassModel) {
      return classTypeSpec(classInheritedProperties, classLocalProperties)
    }

    return TypeSpec
      .interfaceBuilder(kotlinClassName())
      .addModifiers(KModifier.PUBLIC)
      .apply {
        addJacksonPolymorphism(this@objectTypeSpec)
        if (patchable) {
          addSuperinterface(PATCH)
          addAnnotation(
            AnnotationSpec
              .builder(JACKSON_JSON_INCLUDE)
              .addMember("%T.%L", JACKSON_JSON_INCLUDE_INCLUDE, JACKSON_JSON_INCLUDE_NON_EMPTY)
              .build(),
          )
        }
        if (!flattensInheritedProperties) {
          inherits.forEach { inherited ->
            addSuperinterface(inherited.kotlinTypeName())
          }
        }
        directUnionSupertypes.forEach { union ->
          addSuperinterface(union.kotlinClassName())
        }
        inheritedDiscriminatorMappingUnionSupertypes.forEach { union ->
          addSuperinterface(union.kotlinClassName())
        }
        discriminatorMappingUnionSupertypes.forEach { union ->
          addSuperinterface(union.kotlinClassName())
        }
        val declaredProperties =
          if (flattensInheritedProperties) {
            effectiveInheritedProperties + localProperties
          } else {
            localProperties
          }
        declaredProperties.forEach { property ->
          addProperty(propertySpec(property))
        }
      }
  }

  private val GeneratedModel.shouldGenerateClassModel: Boolean
    get() = typeRegistry.options.contains(KotlinTypeRegistry.Option.ImplementModel)

  private val GeneratedModel.shouldGenerateDataClassModel: Boolean
    get() =
      typeRegistry.options.contains(KotlinTypeRegistry.Option.ImplementModel) &&
        this in requestBodyModels &&
        inherits.isEmpty() &&
        !hasInheritors &&
        !hasDiscriminatorFallbackSubclass &&
        !patchable

  private fun GeneratedModel.patchableProperty(wireName: String): Boolean =
    inherits
      .mapNotNull(modelProperties::declarationModel)
      .firstOrNull { parent -> modelProperties.fields(parent).any { it.wireName == wireName } }
      ?.patchableProperty(wireName)
      ?: patchable

  private fun GeneratedModel.classTypeSpec(
    inheritedProperties: List<GeneratedModelProperty>,
    localProperties: List<GeneratedModelProperty>,
  ): TypeSpec.Builder {
    val constructor =
      FunSpec
        .constructorBuilder()
        .apply {
          inheritedProperties.forEach { property ->
            addParameter(
              property.constructorParameterSpec(
                problemDefaults = isProblemModel(),
                patchable = patchableProperty(property.wireName) && !property.patchDiscriminator,
                effective =
                  modelProperties
                    .fields(this@classTypeSpec)
                    .single {
                      it.wireName ==
                        property.wireName
                    }.effective,
              ),
            )
          }
          localProperties.forEach { property ->
            addParameter(
              property.constructorParameterSpec(
                problemDefaults = isProblemModel(),
                patchable = patchable && !property.patchDiscriminator,
                declaresProperty = !(isProblemRootModel() && property.isBaseProblemProperty()),
                effective =
                  modelProperties
                    .fields(this@classTypeSpec)
                    .single {
                      it.wireName ==
                        property.wireName
                    }.effective,
              ),
            )
          }
        }.build()
    val validationInitializer =
      if (!typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)) {
        KotlinModelConstraints
          .initializer(
            modelProperties.fields(this@classTypeSpec),
            modelProperties,
            nonNullableParameters =
              if (isProblemModel()) {
                val defaults =
                  modelProperties
                    .fields(this@classTypeSpec)
                    .filter {
                      it.effective.defaultValue != null && it.effective.allowedValues?.size != 1
                    }.mapTo(mutableSetOf()) { it.storage.name.kotlinIdentifierName }
                constructor.parameters
                  .filter { !it.type.isNullable && it.name in defaults }
                  .mapTo(mutableSetOf()) { it.name }
                  .apply {
                    // Constant parameters are removed later, exposing the runtime's non-null type accessor.
                    val fixedType =
                      modelProperties.fields(this@classTypeSpec).any {
                        it.wireName == "type" && it.effective.allowedValues?.singleOrNull() != null
                      }
                    if (fixedType ||
                      constructor.parameters.none { it.name == "type" && it.type.isNullable }
                    ) {
                      add("type")
                    }
                  }
              } else {
                emptySet()
              },
            patchParameters =
              constructor.parameters
                .filter { (it.type as? ParameterizedTypeName)?.rawType in setOf(PATCH_OP, UPDATE_OP) }
                .mapTo(mutableSetOf()) { it.name },
          ) { it.kotlinTypeName() }
          .takeUnless {
            it.isEmpty()
          }?.let { checks ->
            if (!patchable &&
              isProblemModel() &&
              typeRegistry.problemLibrary == KotlinProblemLibrary.ZALANDO &&
              modelProperties.fields(this).any { it.storage.name == "status" && it.effective.allowedValues?.size == 1 }
            ) {
              // Removing the numeric constructor argument exposes Zalando's StatusType property instead.
              CodeBlock
                .builder()
                .addStatement("val status = this.status?.statusCode")
                .add(checks)
                .build()
            } else {
              checks
            }
          }
      } else {
        null
      }
    val isProblemRootModel = isProblemRootModel()

    return TypeSpec
      .classBuilder(kotlinClassName())
      .addModifiers(KModifier.PUBLIC)
      .primaryConstructor(constructor)
      .apply {
        addJacksonPolymorphism(this@classTypeSpec)
        if (patchable) validationInitializer?.let(::addInitializerBlock)
        addJacksonUnionMemberDeserializerOverride(this@classTypeSpec)
        if (hasInheritors || hasDiscriminatorFallbackSubclass) {
          addModifiers(
            if (canGenerateSealedDiscriminatorFallbackHierarchy) {
              KModifier.SEALED
            } else {
              KModifier.OPEN
            },
          )
        }
        if (isProblemRootModel) {
          configureSourceProblemRootModel(inheritedProperties + localProperties)
        } else {
          inherits
            .firstOrNull { inherited ->
              inherited.modelOrNull(apiIndex)?.isDiscriminatorMappingUnionInterface != true
            }?.let { inherited ->
              superclass(inherited.kotlinTypeName())
              inheritedProperties.forEach { property ->
                addSuperclassConstructorParameter("%N", property.name.kotlinIdentifierName)
              }
            }
        }
        if (patchable) {
          addSuperinterface(PATCH)
          addAnnotation(
            AnnotationSpec
              .builder(JACKSON_JSON_INCLUDE)
              .addMember("%T.%L", JACKSON_JSON_INCLUDE_INCLUDE, JACKSON_JSON_INCLUDE_NON_EMPTY)
              .build(),
          )
        }
        directUnionSupertypes().forEach { union ->
          addSuperinterface(union.kotlinClassName())
        }
        inheritedDiscriminatorMappingUnionSupertypes.forEach { union ->
          addSuperinterface(union.kotlinClassName())
        }
        discriminatorMappingUnionSupertypes.forEach { union ->
          addSuperinterface(union.kotlinClassName())
        }
        localProperties
          .filterNot { property ->
            isProblemRootModel && property.isBaseProblemProperty()
          }.forEach { property ->
            addProperty(
              PropertySpec
                .builder(property.name.kotlinIdentifierName, property.modelPropertyTypeName(patchable))
                .apply {
                  addAnnotations(property.jacksonExternalDiscriminatorAnnotations(AnnotationSpec.UseSiteTarget.GET))
                  if (!patchable) {
                    addAnnotations(property.jacksonInclusionAnnotations())
                  }
                  addAnnotations(
                    property.validationAnnotations(
                      AnnotationSpec.UseSiteTarget.FIELD,
                      patchable = patchable,
                    ),
                  )
                  if (patchable && !property.patchDiscriminator) {
                    mutable(true)
                  }
                  initializer(property.name.kotlinIdentifierName)
                }.build(),
            )
          }

        if (!patchable) validationInitializer?.let(::addInitializerBlock)
      }
  }

  private fun GeneratedModel.isProblemRootModel(): Boolean = inheritanceRootModel() == this && isProblemShape()

  private fun GeneratedModel.isProblemModel(): Boolean = inheritanceRootModel().isProblemShape()

  private fun GeneratedModel.inheritanceRootModel(): GeneratedModel {
    val parent = inherits.firstOrNull()?.modelOrNull(apiIndex)
    return parent?.inheritanceRootModel() ?: this
  }

  private fun GeneratedModel.isProblemShape(): Boolean =
    name.endsWith("Problem") &&
      properties.any { property -> property.name == "type" } &&
      properties.any { property -> property.name == "title" } &&
      properties.any { property -> property.name == "status" }

  private fun GeneratedModelProperty.isBaseProblemProperty(): Boolean =
    serializationName == null && name in baseProblemProperties

  private fun TypeSpec.Builder.configureSourceProblemRootModel(properties: List<GeneratedModelProperty>) {
    when (typeRegistry.problemLibrary) {
      KotlinProblemLibrary.SUNDAY -> configureSundaySourceProblemRootModel(properties)
      KotlinProblemLibrary.ZALANDO -> configureZalandoSourceProblemRootModel(properties)
      KotlinProblemLibrary.QUARKUS ->
        genError("Kotlin/Sunday does not support Quarkus HttpProblem. Use -problem-library sunday or zalando.")
    }
  }

  private fun TypeSpec.Builder.configureSundaySourceProblemRootModel(properties: List<GeneratedModelProperty>) {
    superclass(SUNDAY_HTTP_PROBLEM)
    addSuperclassConstructorParameter(
      "%L",
      sourceProblemBaseArgument(properties, "type", "%T.create(%S)", URI::class, "about:blank"),
    )
    addSuperclassConstructorParameter("%L", sourceProblemBaseArgument(properties, "title", "%L", "null"))
    addSuperclassConstructorParameter("%L", sourceProblemBaseArgument(properties, "status", "%L", "null"))
    addSuperclassConstructorParameter("%L", sourceProblemBaseArgument(properties, "detail", "%L", "null"))
    addSuperclassConstructorParameter("%L", sourceProblemBaseArgument(properties, "instance", "%L", "null"))
  }

  private fun TypeSpec.Builder.configureZalandoSourceProblemRootModel(properties: List<GeneratedModelProperty>) {
    superclass(ZALANDO_ABSTRACT_THROWABLE_PROBLEM)
    addSuperclassConstructorParameter(
      "%L",
      sourceProblemBaseArgument(properties, "type", "%T.create(%S)", URI::class, "about:blank"),
    )
    addSuperclassConstructorParameter("%L", sourceProblemBaseArgument(properties, "title", "%L", "null"))
    addSuperclassConstructorParameter("%L", sourceProblemStatusArgument(properties))
    addSuperclassConstructorParameter("%L", sourceProblemBaseArgument(properties, "detail", "%L", "null"))
    addSuperclassConstructorParameter("%L", sourceProblemBaseArgument(properties, "instance", "%L", "null"))
    addSuperclassConstructorParameter("null")
    addFunction(
      FunSpec
        .builder("getCause")
        .addAnnotation(JACKSON_JSON_IGNORE)
        .returns(ZALANDO_EXCEPTIONAL.copy(nullable = true))
        .addModifiers(KModifier.OVERRIDE)
        .addCode("return super.cause")
        .build(),
    )
  }

  private fun sourceProblemStatusArgument(properties: List<GeneratedModelProperty>): CodeBlock {
    val property =
      properties.firstOrNull { candidate -> candidate.name == "status" }
        ?: return CodeBlock.of("null")
    val name = property.name.kotlinIdentifierName
    return if (property.problemConstructorTypeName().isNullable) {
      CodeBlock.of("%N?.let { %T.valueOf(it) }", name, ZALANDO_STATUS)
    } else {
      CodeBlock.of("%T.valueOf(%N)", ZALANDO_STATUS, name)
    }
  }

  private fun sourceProblemBaseArgument(
    properties: List<GeneratedModelProperty>,
    propertyName: String,
    defaultFormat: String,
    vararg defaultArguments: Any,
  ): CodeBlock {
    val property =
      properties.firstOrNull { candidate -> candidate.name == propertyName }
        ?: return CodeBlock.of(defaultFormat, *defaultArguments)
    val name = property.name.kotlinIdentifierName
    if (defaultFormat == "%L" && defaultArguments.singleOrNull() == "null") {
      return CodeBlock.of("%N", name)
    }
    return if (property.problemConstructorTypeName().isNullable) {
      CodeBlock.of("%N ?: %L", name, CodeBlock.of(defaultFormat, *defaultArguments))
    } else {
      CodeBlock.of("%N", name)
    }
  }

  private fun GeneratedModelProperty.problemConstructorTypeName(): TypeName =
    modelPropertyTypeName().let {
      if (defaultValue != null) it.copy(nullable = modelProperties.acceptsNull(type)) else it
    }

  private fun GeneratedModel.dataClassTypeSpec(properties: List<GeneratedModelProperty>): TypeSpec.Builder {
    val constructor =
      FunSpec
        .constructorBuilder()
        .apply {
          properties.forEach { property ->
            addParameter(
              property.constructorParameterSpec(
                effective =
                  modelProperties
                    .fields(this@dataClassTypeSpec)
                    .single {
                      it.wireName ==
                        property.wireName
                    }.effective,
                declaresProperty = true,
              ),
            )
          }
        }.build()

    return TypeSpec
      .classBuilder(kotlinClassName())
      .addModifiers(KModifier.PUBLIC, KModifier.DATA)
      .primaryConstructor(constructor)
      .apply {
        addJacksonPolymorphism(this@dataClassTypeSpec)
        addJacksonUnionMemberDeserializerOverride(this@dataClassTypeSpec)
        directUnionSupertypes().forEach { union ->
          addSuperinterface(union.kotlinClassName())
        }
        inheritedDiscriminatorMappingUnionSupertypes.forEach { union ->
          addSuperinterface(union.kotlinClassName())
        }
        discriminatorMappingUnionSupertypes.forEach { union ->
          addSuperinterface(union.kotlinClassName())
        }
        properties.forEach { property ->
          addProperty(
            PropertySpec
              .builder(property.name.kotlinIdentifierName, property.modelPropertyTypeName())
              .addAnnotations(property.jacksonExternalDiscriminatorAnnotations(AnnotationSpec.UseSiteTarget.GET))
              .addAnnotations(property.jacksonInclusionAnnotations())
              .addAnnotations(
                property.validationAnnotations(
                  AnnotationSpec.UseSiteTarget.FIELD,
                ),
              ).initializer(property.name.kotlinIdentifierName)
              .build(),
          )
        }
        if (!typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)) {
          KotlinModelConstraints
            .initializer(
              modelProperties.fields(this@dataClassTypeSpec),
              modelProperties,
            ) { it.kotlinTypeName() }
            .takeUnless {
              it.isEmpty()
            }?.let(::addInitializerBlock)
        }
      }
  }

  private fun GeneratedModelProperty.constructorParameterSpec(
    patchable: Boolean = false,
    effective: GeneratedModelProperty = this,
    declaresProperty: Boolean = false,
    problemDefaults: Boolean = false,
  ): ParameterSpec =
    ParameterSpec
      .builder(
        name.kotlinIdentifierName,
        modelPropertyTypeName(patchable).let {
          if (problemDefaults && effective.defaultValue != null && !patchable) {
            it.copy(nullable = modelProperties.acceptsNull(effective.type))
          } else {
            it
          }
        },
      ).apply {
        val parameterProperty =
          declaresProperty &&
            !(
              problemDefaults &&
                !patchable &&
                effective.defaultValue != null &&
                modelPropertyTypeName().isNullable &&
                !modelProperties.acceptsNull(effective.type)
            )
        // A nullable value still needs a creator argument when the wire property is required.
        val requiresPresence =
          !patchable &&
            effective.required &&
            modelProperties.acceptsNull(effective.type) &&
            effective.defaultValue == null
        if (typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)) {
          KotlinNativeSchema
            .annotation(
              if (patchable) effective.copy(required = true) else effective,
              modelProperties,
              typeRegistry.beanValidationTypes,
              AnnotationSpec.UseSiteTarget.PARAM.takeIf { parameterProperty },
              objectSchema =
                KotlinNativeSchema.commonSchema(
                  effective.type,
                  modelProperties,
                ) { it.commonSchemaOwner() },
            )?.let(::addAnnotation)
          if (type.requiresCascadedValidation()) {
            addAnnotation(
              AnnotationSpec
                .builder(
                  typeRegistry.beanValidationTypes.valid,
                ).apply { if (parameterProperty) useSiteTarget(AnnotationSpec.UseSiteTarget.PARAM) }
                .build(),
            )
          }
        }
        addAnnotations(jacksonExternalDiscriminatorAnnotations(AnnotationSpec.UseSiteTarget.PARAM))
        if (serializationName != null ||
          name.kotlinIdentifierName != name ||
          !patchable &&
          (effective.required != required || requiresPresence) &&
          typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)
        ) {
          addAnnotation(
            AnnotationSpec
              .builder(JACKSON_JSON_PROPERTY)
              .addMember("value = %S", serializationName ?: name)
              .apply {
                if (!patchable &&
                  (effective.required != required || requiresPresence)
                ) {
                  addMember("required = %L", effective.required)
                }
              }.build(),
          )
        }
        if (!patchable &&
          (!effective.required || effective != this@constructorParameterSpec || effective.allowedValues != null) &&
          (!modelProperties.acceptsNull(effective.type) || effective.allowedValues?.contains(null) == false) &&
          typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)
        ) {
          addAnnotation(
            AnnotationSpec
              .builder(ClassName("com.fasterxml.jackson.annotation", "JsonSetter"))
              .apply { if (parameterProperty) useSiteTarget(AnnotationSpec.UseSiteTarget.PARAM) }
              .addMember("nulls = %T.FAIL", ClassName("com.fasterxml.jackson.annotation", "Nulls"))
              .build(),
          )
        }
        if (patchable) {
          defaultValue("%T.none()", PATCH_OP)
        } else if (problemDefaults && effective.defaultValue != null) {
          defaultValue(
            requireNotNull(
              KotlinModelDefaults.code(
                effective.defaultValue,
                modelPropertyTypeName(),
                modelProperties.declarationModel(type),
                kotlinEnumEntries,
              ),
            ) { "Unsupported problem default for '$name'" },
          )
        } else if ((!required || type.nullable) && !requiresPresence) {
          defaultValue(
            KotlinModelDefaults.code(
              defaultValue,
              modelPropertyTypeName(),
              modelProperties.declarationModel(type),
              kotlinEnumEntries,
            )
              ?: CodeBlock.of("null"),
          )
        }
      }.build()

  private fun GeneratedModel.objectUnionTypeSpecOrNull(): TypeSpec.Builder? {
    if (!isObjectUnionSealedInterface) {
      return null
    }

    val unionTypeName = kotlinClassName()
    val cases = unionCaseModels()
    val directCases = usesDirectUnionCases(unionTypeName, cases)

    return TypeSpec
      .interfaceBuilder(unionTypeName)
      .addModifiers(KModifier.PUBLIC, KModifier.SEALED)
      .apply {
        if (typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)) {
          addAnnotation(
            AnnotationSpec
              .builder(JACKSON_JSON_DESERIALIZE)
              .addMember("using = %T::class", unionTypeName.nestedClass("Deserializer"))
              .build(),
          )
        }
        if (!directCases) {
          cases.forEach { model ->
            addType(model.unionCaseType(unionTypeName))
          }
        }
        if (typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)) {
          addType(deserializerType(unionTypeName, cases, directCases))
        }
      }
  }

  private fun GeneratedModel.unionCaseType(unionTypeName: ClassName): TypeSpec {
    val caseTypeName = unionCaseTypeName(unionTypeName)
    val valueTypeName = kotlinClassName()

    return TypeSpec
      .classBuilder(caseTypeName)
      .addModifiers(KModifier.PUBLIC, KModifier.DATA)
      .primaryConstructor(
        FunSpec
          .constructorBuilder()
          .addParameter("value", valueTypeName)
          .build(),
      ).addProperty(
        PropertySpec
          .builder("value", valueTypeName, KModifier.PUBLIC)
          .initializer("value")
          .build(),
      ).addSuperinterface(unionTypeName)
      .apply {
        if (typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)) {
          addSuperinterface(typeRegistry.beanValidationTypes.serializableModel)
          addFunction(
            FunSpec
              .builder("validationFields")
              .addModifiers(KModifier.OVERRIDE)
              .addKdoc("Delegates the union case's participating wire fields to its payload.\n")
              .returns(MAP.parameterizedBy(STRING, ANY.copy(nullable = true)))
              .addStatement("return value.validationFields()")
              .build(),
          )
          propertySpecs.replaceAll { property ->
            property
              .toBuilder()
              .addAnnotation(
                AnnotationSpec
                  .builder(
                    typeRegistry.beanValidationTypes.valid,
                  ).useSiteTarget(AnnotationSpec.UseSiteTarget.GET)
                  .build(),
              ).build()
          }
        }
      }.build()
  }

  private fun GeneratedModel.deserializerType(
    unionTypeName: ClassName,
    cases: List<GeneratedModel>,
    directCases: Boolean,
  ): TypeSpec {
    val deserialize =
      FunSpec
        .builder("deserialize")
        .addModifiers(KModifier.PUBLIC, KModifier.OVERRIDE)
        .addParameter("parser", JACKSON_JSON_PARSER)
        .addParameter("context", JACKSON_DESERIALIZATION_CONTEXT)
        .returns(unionTypeName)
        .apply {
          if (typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)) {
            addStatement(
              "val %L = %T.read(parser, context)",
              if (typeRegistry.problemLibrary ==
                KotlinProblemLibrary.SUNDAY &&
                cases.all { it.isProblemModel() }
              ) {
                "rawTree"
              } else {
                "tree"
              },
              ClassName("io.outfoxx.sunday.validation", "WireTree"),
            )
          } else {
            addStatement(
              "val %L = context.readTree(parser)",
              if (typeRegistry.problemLibrary ==
                KotlinProblemLibrary.SUNDAY &&
                cases.all { it.isProblemModel() }
              ) {
                "rawTree"
              } else {
                "tree"
              },
            )
          }
          if (typeRegistry.problemLibrary == KotlinProblemLibrary.SUNDAY && cases.all { it.isProblemModel() }) {
            addStatement(
              "val tree = %T.normalized(rawTree)",
              ClassName("io.outfoxx.sunday.problems", "ProblemDecoding"),
            )
          }
        }.apply {
          if (typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints) &&
            modelProperties.hasUnionCommonRules(this@deserializerType)
          ) {
            beginControlFlow("try")
            addStatement(
              "%T.response(tree.properties().associate { it.key to it.value }, %T::class.java)",
              typeRegistry.beanValidationTypes.modelValidation,
              unionTypeName.nestedClass("CommonPropertiesValidation"),
            )
            nextControlFlow("catch (failure: %T)", typeRegistry.beanValidationTypes.constraintViolationException)
            addStatement("throw %T.from(parser, failure.message, failure)", JACKSON_JSON_MAPPING_EXCEPTION)
            endControlFlow()
          }
        }.apply {
          val discriminator = unionDiscriminator(cases)
          if (discriminator != null) {
            addStatement("val discriminatorValue = tree.get(%S)?.asText()", discriminator.wireName)
            discriminator.cases.forEach { case ->
              beginControlFlow("if (discriminatorValue == %S)", case.value)
              if (unionMode == GeneratedModel.UnionMode.ONE_OF) {
                beginControlFlow("if (!(%L))", KotlinOneOfSelection.matches(case.model, modelProperties))
                addStatement(
                  "throw %T.from(parser, %S)",
                  JACKSON_JSON_MAPPING_EXCEPTION,
                  "invalid union case for \"$name\"",
                )
                endControlFlow()
              }
              addStatement(
                "return %L",
                case.model.unionCaseDecodeCode(unionTypeName, directCases),
              )
              endControlFlow()
            }
            val fallback = discriminatorFallbacks[this@deserializerType]?.takeUnless { it.externallyDiscriminated }
            if (fallback == null) {
              addStatement(
                "throw %T.from(parser, %S)",
                JACKSON_JSON_MAPPING_EXCEPTION,
                "unsupported value for \"${discriminator.wireName}\"",
              )
            } else {
              beginControlFlow(
                "if (tree.get(%S) == null || !tree.get(%S).isTextual)",
                discriminator.wireName,
                discriminator.wireName,
              )
              addStatement(
                "throw %T.from(parser, %S)",
                JACKSON_JSON_MAPPING_EXCEPTION,
                "missing or non-string value for \"${discriminator.wireName}\"",
              )
              endControlFlow()
              val hierarchyTypeName = kotlinClassName()
              val fallbackTypeName = ClassName(hierarchyTypeName.packageName, fallback.modelName.toUpperCamelCase())
              addStatement("return parser.codec.treeToValue(tree, %T::class.java)", fallbackTypeName)
            }
          } else if (unionMode != GeneratedModel.UnionMode.ONE_OF) {
            // Open alternatives may share distinguishing fields, so only a complete decode selects a case.
            val processingException = ClassName("com.fasterxml.jackson.core", "JsonProcessingException")
            addStatement("val failures = mutableListOf<%T>()", processingException)
            cases.forEach { model ->
              beginControlFlow("try")
              addStatement("return %L", model.unionCaseDecodeCode(unionTypeName, directCases))
              nextControlFlow("catch (cause: %T)", processingException)
              addStatement("failures.add(cause)")
              endControlFlow()
            }
            addStatement(
              "val failure = %T.from(parser, %S)",
              JACKSON_JSON_MAPPING_EXCEPTION,
              "unable to determine union case for \"$name\"",
            )
            addStatement("failures.forEach(failure::addSuppressed)")
            addStatement("throw failure")
          } else {
            addCode(
              KotlinOneOfSelection.decode(name, unionTypeName, cases, modelProperties) { model ->
                model.unionCaseDecodeCode(unionTypeName, directCases)
              },
            )
          }
        }.build()

    return TypeSpec
      .classBuilder("Deserializer")
      .addModifiers(KModifier.PUBLIC)
      .superclass(JACKSON_JSON_DESERIALIZER.parameterizedBy(unionTypeName))
      .addFunction(deserialize)
      .build()
  }

  private fun GeneratedModel.unionCaseDecodeCode(
    unionTypeName: ClassName,
    directCases: Boolean,
  ): CodeBlock =
    if (directCases) {
      CodeBlock.of("parser.codec.treeToValue(tree, %T::class.java)", kotlinClassName())
    } else {
      CodeBlock.of(
        "%T(parser.codec.treeToValue(tree, %T::class.java))",
        unionCaseTypeName(unionTypeName),
        kotlinClassName(),
      )
    }

  private fun GeneratedModel.propertySpec(property: GeneratedModelProperty): PropertySpec {
    val propertyType = property.modelPropertyTypeName(patchable)
    val implementation = property.target("kotlinClient", "kotlin")?.implementation

    return PropertySpec
      .builder("`${property.name.kotlinIdentifierName}`", propertyType)
      .apply {
        addAnnotations(property.jacksonExternalDiscriminatorAnnotations(AnnotationSpec.UseSiteTarget.GET))
        if (!patchable) addAnnotations(property.jacksonInclusionAnnotations())
        addAnnotations(
          property.validationAnnotations(
            AnnotationSpec.UseSiteTarget.GET,
          ),
        )
        if (patchable && !property.patchDiscriminator) {
          mutable(true)
        }
        if (implementation != null) {
          getter(
            FunSpec
              .getterBuilder()
              .addStatement(implementation.code, *implementation.parameters.toCodeParameters())
              .build(),
          )
        }
      }.build()
  }

  private fun GeneratedModelProperty.jacksonInclusionAnnotations(): List<AnnotationSpec> =
    if (!required &&
      !modelProperties.acceptsNull(type) &&
      typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)
    ) {
      listOf(
        AnnotationSpec
          .builder(JACKSON_JSON_INCLUDE)
          .useSiteTarget(AnnotationSpec.UseSiteTarget.GET)
          .addMember("%T.NON_NULL", JACKSON_JSON_INCLUDE_INCLUDE)
          .build(),
      )
    } else {
      emptyList()
    }

  private fun GeneratedModelProperty.jacksonExternalDiscriminatorAnnotations(
    useSiteTarget: AnnotationSpec.UseSiteTarget,
  ): List<AnnotationSpec> {
    if (!typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)) {
      return emptyList()
    }

    val discriminator = externalDiscriminator ?: return emptyList()
    val mappedTypes =
      type
        .modelOrNull(apiIndex)
        ?.discriminatorMappings
        .orEmpty()
        .mapNotNull { (value, typeRef) ->
          val mappedModel = typeRef.modelOrNull(apiIndex) ?: return@mapNotNull null
          value to mappedModel.kotlinClassName()
        }
    if (mappedTypes.isEmpty()) {
      return emptyList()
    }

    return listOf(
      AnnotationSpec
        .builder(JACKSON_JSON_TYPEINFO)
        .useSiteTarget(useSiteTarget)
        .addMember("use = %T.%L", JACKSON_JSON_TYPEINFO_ID, JACKSON_JSON_TYPEINFO_ID_NAME)
        .addMember("include = %T.%L", JACKSON_JSON_TYPEINFO_AS, JACKSON_JSON_TYPEINFO_AS_EXTERNAL_PROPERTY)
        .addMember("property = %S", discriminator)
        .build(),
      AnnotationSpec
        .builder(JACKSON_JSON_SUBTYPES)
        .useSiteTarget(useSiteTarget)
        .addMember(
          CodeBlock
            .builder()
            .add("value = [")
            .indent()
            .apply {
              mappedTypes.forEachIndexed { index, (value, typeName) ->
                if (index == 0) {
                  add("\n")
                } else {
                  add(",\n")
                }
                add("%T(value = %T::class, name = %S)", JACKSON_JSON_SUBTYPES_TYPE, typeName, value)
              }
            }.unindent()
            .add("\n]")
            .build(),
        ).build(),
    )
  }

  private fun TypeSpec.Builder.addJacksonPolymorphism(model: GeneratedModel) {
    if (!typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)) {
      return
    }

    val discriminatorName = model.discriminator ?: model.externalDiscriminatorNameOrNull() ?: return
    val discriminator =
      modelProperties
        .fields(model)
        .firstOrNull {
          it.effective.name == discriminatorName || it.wireName == discriminatorName
        }?.wireName ?: discriminatorName
    val include =
      if (model.discriminator == null) {
        JACKSON_JSON_TYPEINFO_AS_EXTERNAL_PROPERTY
      } else {
        JACKSON_JSON_TYPEINFO_AS_EXISTING_PROPERTY
      }
    val mappedTypes =
      model.discriminatorMappings
        .mapNotNull { (value, typeRef) ->
          val mappedModel = typeRef.modelOrNull(apiIndex) ?: return@mapNotNull null
          value to mappedModel.kotlinClassName()
        }.ifEmpty {
          model.directInheritors.map { inheritor ->
            (inheritor.discriminatorValue ?: inheritor.name) to inheritor.kotlinClassName()
          }
        }
    if (mappedTypes.isEmpty()) {
      return
    }

    addAnnotation(
      AnnotationSpec
        .builder(JACKSON_JSON_TYPEINFO)
        .addMember("use = %T.%L", JACKSON_JSON_TYPEINFO_ID, JACKSON_JSON_TYPEINFO_ID_NAME)
        .addMember("include = %T.%L", JACKSON_JSON_TYPEINFO_AS, include)
        .addMember("property = %S", discriminator)
        .apply {
          discriminatorFallbacks[model]?.let { fallback ->
            val hierarchyTypeName = model.kotlinClassName()
            val fallbackTypeName = ClassName(hierarchyTypeName.packageName, fallback.modelName.toUpperCamelCase())
            addMember("defaultImpl = %T::class", fallbackTypeName)
          }
          if (include == JACKSON_JSON_TYPEINFO_AS_EXISTING_PROPERTY || discriminatorFallbacks[model] != null) {
            // Subtype constructors still need the discriminator after Jackson uses it to select the type.
            addMember("visible = true")
          }
        }.build(),
    )
    addAnnotation(
      AnnotationSpec
        .builder(JACKSON_JSON_SUBTYPES)
        .addMember(
          CodeBlock
            .builder()
            .add("value = [")
            .indent()
            .apply {
              mappedTypes.forEachIndexed { index, (value, typeName) ->
                if (index == 0) {
                  add("\n")
                } else {
                  add(",\n")
                }
                add("%T(value = %T::class, name = %S)", JACKSON_JSON_SUBTYPES_TYPE, typeName, value)
              }
            }.unindent()
            .add("\n]")
            .build(),
        ).build(),
    )
  }

  private fun TypeSpec.Builder.addJacksonUnionMemberDeserializerOverride(model: GeneratedModel) {
    if (!typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)) {
      return
    }
    if (model.directUnionSupertypes().isEmpty() && model.discriminatorMappingUnionSupertypes.isEmpty()) {
      return
    }

    addAnnotation(
      AnnotationSpec
        .builder(JACKSON_JSON_DESERIALIZE)
        .addMember("using = %T::class", JACKSON_JSON_DESERIALIZER_NONE)
        .build(),
    )
  }

  private fun GeneratedModelProperty.modelPropertyTypeName(patchable: Boolean = false): TypeName =
    if (patchable && !patchDiscriminator) {
      val base = if (patchDeletionAllowed == true) PATCH_OP else UPDATE_OP
      base.parameterizedBy(type.kotlinTypeName().copy(nullable = false).withCascadedValidation(type))
    } else {
      type.kotlinTypeName().copy(nullable = type.nullable || !required).withCascadedValidation(type)
    }

  private fun GeneratedTypeRef.requiresCascadedValidation(): Boolean =
    modelProperties.declarationModel(this)?.let { model ->
      model.kind in setOf(GeneratedModel.Kind.OBJECT, GeneratedModel.Kind.UNION) ||
        model.nominal ||
        model.kind == GeneratedModel.Kind.ENUM &&
        model.unknownValue != null
    } == true

  private fun TypeName.withCascadedValidation(type: GeneratedTypeRef): TypeName {
    if (!typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints) ||
      this !is ParameterizedTypeName
    ) {
      return this
    }
    val resolved = modelProperties.declarationType(type)
    val model = modelProperties.declarationModel(type)
    val arguments =
      when {
        resolved.kind == GeneratedTypeRef.Kind.MAP -> listOf(GeneratedTypeRef.scalar("string")) + resolved.arguments
        model?.kind == GeneratedModel.Kind.MAP -> listOf(GeneratedTypeRef.scalar("string")) + model.aliases
        resolved.arguments.isNotEmpty() -> resolved.arguments
        model?.kind == GeneratedModel.Kind.ARRAY -> model.aliases
        else -> emptyList()
      }
    if (arguments.size != typeArguments.size) return this
    val annotated =
      typeArguments.zip(arguments).map { (name, reference) ->
        val elementSchema =
          KotlinNativeSchema.annotation(
            nativePayloads.property(reference),
            modelProperties,
            typeRegistry.beanValidationTypes,
            objectSchema = KotlinNativeSchema.commonSchema(reference, modelProperties) { it.commonSchemaOwner() },
          )
        val nested =
          name.withCascadedValidation(reference).let {
            it.copy(annotations = it.annotations + listOfNotNull(elementSchema))
          }
        if (reference.requiresCascadedValidation() && name !is ParameterizedTypeName) {
          nested.copy(
            annotations =
              nested.annotations + AnnotationSpec.builder(typeRegistry.beanValidationTypes.valid).build(),
          )
        } else {
          nested
        }
      }
    // Preserve type-use constraint locations on executable constructor parameters as well as getters.
    return rawType.parameterizedBy(annotated).copy(
      nullable = isNullable,
      annotations = annotations + AnnotationSpec.builder(JvmSuppressWildcards::class).build(),
    )
  }

  private fun GeneratedModelProperty.validationAnnotations(
    useSiteTarget: AnnotationSpec.UseSiteTarget? = null,
    patchable: Boolean = false,
  ): List<AnnotationSpec> {
    if (!typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)) return emptyList()
    return buildList {
      KotlinNativeSchema
        .annotation(
          if (patchable) copy(required = true) else this@validationAnnotations,
          modelProperties,
          typeRegistry.beanValidationTypes,
          useSiteTarget,
          objectSchema = KotlinNativeSchema.commonSchema(type, modelProperties) { it.commonSchemaOwner() },
        )?.let(::add)
      if (type.requiresCascadedValidation()) {
        add(AnnotationSpec.builder(typeRegistry.beanValidationTypes.valid).withUseSiteTarget(useSiteTarget).build())
      }
      if (type.format.equals("email", ignoreCase = true)) {
        add(AnnotationSpec.builder(typeRegistry.beanValidationTypes.email).withUseSiteTarget(useSiteTarget).build())
      }
    }
  }

  private fun AnnotationSpec.Builder.withUseSiteTarget(
    useSiteTarget: AnnotationSpec.UseSiteTarget?,
  ): AnnotationSpec.Builder =
    apply {
      if (useSiteTarget != null) {
        useSiteTarget(useSiteTarget)
      }
    }

  private fun GeneratedProblem.problemType(): TypeSpec.Builder {
    val problemTypeName = typeName()
    val constructorBuilder =
      FunSpec
        .constructorBuilder()
        .apply {
          if (typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)) {
            addAnnotation(JACKSON_JSON_CREATOR)
          }
        }

    fields.forEach { field ->
      constructorBuilder.addParameter(field.problemParameterSpec())
    }

    val typeBuilder =
      TypeSpec
        .classBuilder(problemTypeName)
        .addType(
          TypeSpec
            .companionObjectBuilder()
            .addProperty(
              PropertySpec
                .builder("TYPE", STRING)
                .addModifiers(KModifier.CONST)
                .initializer("%S", resolvedTypeUri(options.defaultProblemBaseUri))
                .build(),
            ).addProperty(
              PropertySpec
                .builder("TYPE_URI", URI::class.asTypeName())
                .initializer("%T(%L)", URI::class.asTypeName(), "TYPE")
                .build(),
            ).build(),
        )

    fields.forEach { field ->
      typeBuilder.addProperty(
        PropertySpec
          .builder(
            field.name.kotlinIdentifierName,
            field.problemTypeName(),
            KModifier.PUBLIC,
          ).initializer(field.name.kotlinIdentifierName)
          .build(),
      )
    }

    if (typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)) {
      typeBuilder.addAnnotation(
        AnnotationSpec
          .builder(JACKSON_JSON_TYPENAME)
          .addMember("%T.TYPE", problemTypeName)
          .build(),
      )
    }

    when (typeRegistry.problemLibrary) {
      KotlinProblemLibrary.SUNDAY ->
        configureSundayProblemType(typeBuilder, constructorBuilder)

      KotlinProblemLibrary.ZALANDO ->
        configureZalandoProblemType(typeBuilder, constructorBuilder)

      KotlinProblemLibrary.QUARKUS ->
        genError("Kotlin/Sunday does not support Quarkus HttpProblem. Use -problem-library sunday or zalando.")
    }

    return typeBuilder
  }

  private fun GeneratedProblem.configureSundayProblemType(
    typeBuilder: TypeSpec.Builder,
    constructorBuilder: FunSpec.Builder,
  ) {
    constructorBuilder.addParameter(
      ParameterSpec
        .builder("instance", URI::class.asTypeName().copy(nullable = true))
        .defaultValue("null")
        .build(),
    )

    typeBuilder
      .superclass(SUNDAY_HTTP_PROBLEM)
      .primaryConstructor(
        constructorBuilder
          .addParameter(detailParameter())
          .addParameter(ParameterSpec.builder("title", STRING.copy(nullable = true)).defaultValue("%S", title).build())
          .addParameter(
            ParameterSpec.builder("status", INT.copy(nullable = true)).defaultValue("%L", status ?: "null").build(),
          ).build(),
      ).addSuperclassConstructorParameter("TYPE_URI")
      .addSuperclassConstructorParameter("title")
      .addSuperclassConstructorParameter("status")
      .addSuperclassConstructorParameter("detail")
      .addSuperclassConstructorParameter("instance")
    if (typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations)) {
      typeBuilder.addSundayProblemCreator(typeName())
    }
  }

  private fun GeneratedProblem.configureZalandoProblemType(
    typeBuilder: TypeSpec.Builder,
    constructorBuilder: FunSpec.Builder,
  ) {
    constructorBuilder
      .addParameter(
        ParameterSpec
          .builder("instance", URI::class.asTypeName().copy(nullable = true))
          .defaultValue("null")
          .build(),
      ).addParameter(
        ParameterSpec
          .builder("cause", ZALANDO_THROWABLE_PROBLEM.copy(nullable = true))
          .defaultValue("null")
          .build(),
      )

    typeBuilder
      .superclass(ZALANDO_ABSTRACT_THROWABLE_PROBLEM)
      .primaryConstructor(constructorBuilder.addParameter(detailParameter()).build())
      .addSuperclassConstructorParameter("TYPE_URI")
      .addSuperclassConstructorParameter("%S", requiredTitle())
      .addSuperclassConstructorParameter("%T.%L", ZALANDO_STATUS, HttpStatus.valueOf(requiredStatus()).name)
      .addSuperclassConstructorParameter("detail")
      .addSuperclassConstructorParameter("instance")
      .addSuperclassConstructorParameter("cause")
      .addFunction(
        FunSpec
          .builder("getCause")
          .addAnnotation(JACKSON_JSON_IGNORE)
          .returns(ZALANDO_EXCEPTIONAL.copy(nullable = true))
          .addModifiers(KModifier.OVERRIDE)
          .addCode("return super.cause")
          .build(),
      )
  }

  private fun GeneratedModelProperty.problemParameterSpec(): ParameterSpec =
    ParameterSpec
      .builder(name.kotlinIdentifierName, problemTypeName())
      .apply {
        if (serializationName != null || name.kotlinIdentifierName != name) {
          addAnnotation(
            AnnotationSpec
              .builder(JACKSON_JSON_PROPERTY)
              .addMember("value = %S", serializationName ?: name)
              .build(),
          )
        }
      }.build()

  private fun GeneratedModelProperty.problemTypeName(): TypeName = type.kotlinTypeName().copy(nullable = type.nullable)

  private fun GeneratedProblem.requiredStatus(): Int = status ?: genError("Problem '$name' is missing status")

  private fun GeneratedProblem.requiredTitle(): String = title ?: genError("Problem '$name' is missing title")

  private fun GeneratedProblem.detailParameter(): ParameterSpec =
    ParameterSpec
      .builder("detail", STRING.copy(nullable = true))
      .defaultValue("%S", detail)
      .build()

  private fun GeneratedService.baseURLCompanionType(): TypeSpec? {
    val baseUri = baseUri ?: return null
    val companionTypeBuilder = TypeSpec.companionObjectBuilder()

    typeRegistry.addGeneratedTo(companionTypeBuilder, false)
    companionTypeBuilder.addFunction(
      FunSpec
        .builder("baseURL")
        .returns(URI_TEMPLATE)
        .apply {
          baseUriParameters.forEach { parameter ->
            addParameter(baseUriParameterSpec(parameter))
          }
        }.addCode("return %T(⇥\n", URI_TEMPLATE)
        .addCode("%S,\nmapOf(", baseUri)
        .apply {
          baseUriParameters.forEachIndexed { index, parameter ->
            addCode("%S to %N", parameter.serializationName ?: parameter.name, parameter.name.kotlinIdentifierName)
            if (index < baseUriParameters.size - 1) {
              addCode(", ")
            }
          }
        }.addCode(")⇤\n)\n")
        .build(),
    )

    return companionTypeBuilder.build()
  }

  private fun baseUriParameterSpec(parameter: GeneratedParameter): ParameterSpec {
    val typeName =
      parameter.type
        .kotlinTypeName()
        .copy(nullable = parameter.isNullableParameter(GenerationMode.Client))

    return ParameterSpec
      .builder(parameter.name.kotlinIdentifierName, typeName)
      .apply {
        parameter.defaultValue?.let { defaultValue ->
          defaultValue("%L", parameter.baseUriDefaultValueCode(defaultValue, typeName.copy(nullable = false)))
        }
      }.build()
  }

  private fun GeneratedParameter.baseUriDefaultValueCode(
    defaultValue: Any,
    typeName: TypeName,
  ): CodeBlock {
    val model = modelProperties.declarationModel(type)
    if (model?.let(nominalTypes::branches)?.isNotEmpty() == true) {
      return CodeBlock.of("%T.fromString(%S)", typeName, defaultValue.toString())
    }
    return KotlinModelDefaults.code(defaultValue.toString(), typeName, model, kotlinEnumEntries)
      ?: valueCode(defaultValue)
  }

  private fun GeneratedOperation.operationParameters(): List<GeneratedOperationParameter> {
    val names = NameAllocator()
    return operationParameterViews(
      identifierName = { parameter -> parameter.name.kotlinIdentifierName },
      allocateName = { _, proposedName -> names.newName(proposedName) },
    )
  }

  private fun generateOperation(
    operation: GeneratedOperation,
    validationPackage: String,
    operationParameters: List<GeneratedOperationParameter>,
    transport: CodeBlock,
  ): FunSpec {
    val isDirectTransportCall = operation.streaming != null || operation.exchange != null
    val functionBuilder =
      FunSpec
        .builder(operation.id.kotlinIdentifierName)
        .returns(UNIT)

    if (isDirectTransportCall && operation.streaming?.kind != GeneratedStreaming.Kind.EVENT_STREAM) {
      functionBuilder.addModifiers(KModifier.SUSPEND)
    }

    operation.documentation?.description?.let { description ->
      functionBuilder.addKdoc("$description\n")
    }

    operationParameters
      .filterNot { parameter -> parameter.isConstant }
      .map { parameter -> parameterSpec(parameter) }
      .forEach(functionBuilder::addParameter)

    operation.requestBody?.let { requestBody ->
      functionBuilder.addParameter(
        ParameterSpec
          .builder(
            "body",
            requestBody.kotlinTypeName().let { if (requestBody.required) it else it.copy(nullable = true) },
          ).apply { if (!requestBody.required) defaultValue("null") }
          .build(),
      )
    }

    val response = operation.primarySuccessResponse()
    val responseTypeName = operation.returnTypeName(response)
    functionBuilder.returns(responseTypeName)

    functionBuilder.addCode(operation.transportCall(response, operationParameters, transport, validationPackage))

    return functionBuilder.build()
  }

  private fun GeneratedOperation.transportCall(
    response: GeneratedResponse?,
    operationParameters: List<GeneratedOperationParameter>,
    transport: CodeBlock,
    validationPackage: String,
  ): CodeBlock {
    if (streaming == null && exchange == null) {
      return operationCall(response, operationParameters, transport, validationPackage)
    }

    val factoryMethod =
      when {
        streaming?.kind == GeneratedStreaming.Kind.EVENT_SOURCE -> "eventSource"
        streaming?.kind == GeneratedStreaming.Kind.EVENT_STREAM -> "eventStream"
        exchange == GeneratedExchange.REQUEST -> "transportRequest"
        exchange == GeneratedExchange.RESPONSE -> "transportResponse"
        else -> error("Operation exchange or streaming mode is required for direct transport calls")
      }

    val builder = CodeBlock.builder()
    val contentTypeParameter = operationParameters.contentTypeParameterOrNull()
    builder.add("return %L\n⇥.%L(⇥\n", transport, factoryMethod)
    builder.add("method = %T.%L", SUNDAY_METHOD, sundayRequestMethod())
    builder.add(",\n")
    builder.add("pathTemplate = %S", path)
    parameterValidation(operationParameters, validationPackage)?.let { builder.add(",\nparameterValidation = %L", it) }

    operationParameters
      .withLocation(GeneratedParameter.Location.PATH)
      .takeIf { parameters -> parameters.isNotEmpty() }
      ?.let { parameters ->
        builder.add(",\n")
        builder.add(parametersCode("pathParameters", parameters))
      }

    operationParameters
      .withLocation(GeneratedParameter.Location.QUERY)
      .takeIf { parameters -> parameters.isNotEmpty() }
      ?.let { parameters ->
        builder.add(",\n")
        builder.add(parametersCode("queryParameters", parameters))
      }

    requestBody?.let { requestBody ->
      builder.add(",\n")
      builder.add("body = body")
      builder.add(",\n")
      builder.add("contentTypes = %L", contentTypesCode(requestBody, contentTypeParameter))
      if (streaming == null &&
        !requestBody.isKotlinStreamingRequestBody &&
        typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)
      ) {
        builder.add(
          ",\nrequestValidation = %L",
          nativePayloads.callback(requestBody.type, request = true, placement = validationPackage),
        )
      }
    }

    if (response?.takeUnless { it.isNoContent }?.type != null || streaming != null) {
      builder.add(",\n")
      if (streaming != null) {
        builder.add("acceptTypes = %L", mediaTypesArray(GeneratedMediaSelection.EVENT_STREAM))
      } else {
        builder.add("acceptTypes = %L", acceptTypesCode(response))
      }
    }

    if (streaming?.kind == GeneratedStreaming.Kind.EVENT_STREAM) {
      builder.add(",\n")
      builder.add("decoder = %L", eventStreamDecoder(response))
    }

    operationParameters
      .withLocation(GeneratedParameter.Location.HEADER)
      .filterNot { parameter -> parameter == contentTypeParameter }
      .takeIf { parameters -> parameters.isNotEmpty() }
      ?.let { parameters ->
        builder.add(",\n")
        builder.add(parametersCode("headers", parameters))
      }

    builder.add("⇤\n)⇤\n⇤")

    return builder.build()
  }

  private fun GeneratedOperation.operationCall(
    response: GeneratedResponse?,
    operationParameters: List<GeneratedOperationParameter>,
    transport: CodeBlock,
    validationPackage: String,
  ): CodeBlock {
    val requestType = requestBody?.kotlinTypeName()?.copy(nullable = false) ?: UNIT
    val responseType = responseBodyTypeName(response)
    val contentTypeParameter = operationParameters.contentTypeParameterOrNull()
    val builder = CodeBlock.builder()
    val operationFunction = if (isNullifyingOperation) SUNDAY_NULLABLE_OPERATION_FUNCTION else SUNDAY_OPERATION_FUNCTION

    builder.add(
      "return %L.%M<%T,·%T,·%T,·%T>(⇥\n",
      transport,
      operationFunction,
      requestType,
      responseType,
      requestTypeVariable,
      responseTypeVariable,
    )
    builder.add("%T(⇥\n", SUNDAY_OPERATION_SPEC)
    builder.add("method = %T.%L", SUNDAY_METHOD, sundayRequestMethod())
    builder.add(",\npathTemplate = %S", path)
    parameterValidation(operationParameters, validationPackage)?.let { builder.add(",\nparameterValidation = %L", it) }

    operationParameters
      .withLocation(GeneratedParameter.Location.PATH)
      .takeIf { parameters -> parameters.isNotEmpty() }
      ?.let { parameters ->
        builder.add(",\n")
        builder.add(parametersCode("pathParameters", parameters))
      }

    operationParameters
      .withLocation(GeneratedParameter.Location.QUERY)
      .takeIf { parameters -> parameters.isNotEmpty() }
      ?.let { parameters ->
        builder.add(",\n")
        builder.add(parametersCode("queryParameters", parameters))
      }

    requestBody?.let { requestBody ->
      builder.add(",\nbody = body")
      builder.add(",\ncontentTypes = %L", contentTypesCode(requestBody, contentTypeParameter))
      if (!requestBody.isKotlinStreamingRequestBody &&
        typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)
      ) {
        builder.add(
          ",\nrequestValidation = %L",
          nativePayloads.callback(requestBody.type, request = true, placement = validationPackage),
        )
      }
    }

    if (response?.takeUnless { it.isNoContent }?.type != null) {
      builder.add(",\nacceptTypes = %L", acceptTypesCode(response))
      if (typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)) {
        builder.add(
          ",\nresponseValidation = %L",
          nativePayloads.callback(response.type!!, request = false, placement = validationPackage),
        )
      }
    }

    operationParameters
      .withLocation(GeneratedParameter.Location.HEADER)
      .filterNot { parameter -> parameter == contentTypeParameter }
      .takeIf { parameters -> parameters.isNotEmpty() }
      ?.let { parameters ->
        builder.add(",\n")
        builder.add(parametersCode("headers", parameters))
      }

    builder.add("⇤\n)")
    nullify?.takeIf { isNullifyingOperation }?.let { nullify ->
      builder.add(",\n")
      builder.add(nullifySpecCode(nullify))
    }
    builder.add("⇤\n)\n")

    return builder.build()
  }

  private fun GeneratedOperation.nullifySpecCode(nullify: GeneratedNullify): CodeBlock {
    val problemTypeNames =
      nullify.problems
        .filter { problem -> problems.any { referenced -> referenced.name == problem.name } }
        .mapNotNull { problem -> problem.problemTypeNameOrNull() }
    val builder = CodeBlock.builder()

    builder.add("%T(⇥\n", SUNDAY_NULLIFY_SPEC)
    builder.add("statuses = listOf(%L)", nullify.statuses.joinToString(", "))
    builder.add(",\n")
    builder.add("problemTypes = listOf(")
    problemTypeNames.forEachIndexed { index, problemTypeName ->
      if (index > 0) {
        builder.add(", ")
      }
      builder.add("%T::class", problemTypeName)
    }
    builder.add(")")
    builder.add("⇤\n)")

    return builder.build()
  }

  private fun GeneratedOperation.sundayRequestMethod(): String =
    when (method.uppercase()) {
      "SUBSCRIBE" -> "Get"
      "PUBLISH" -> "Post"
      else -> method.lowercase().replaceFirstChar { it.titlecase() }
    }

  private fun parameterSpec(parameter: GeneratedOperationParameter): ParameterSpec =
    ParameterSpec
      .builder(parameter.name, parameter.typeName())
      .apply {
        when {
          parameter.defaultValue != null -> {
            defaultValue(parameter.defaultValueCode())
          }
          parameter.typeName().isNullable -> defaultValue("null")
        }
      }.build()

  private fun GeneratedOperationParameter.defaultValueCode(): CodeBlock {
    val model = modelProperties.declarationModel(type)
    if (model?.let(nominalTypes::branches)?.isNotEmpty() == true) {
      return CodeBlock.of("%T.fromString(%S)", typeName().copy(nullable = false), defaultValue.toString())
    }
    return KotlinModelDefaults.code(defaultValue?.toString(), typeName(), model, kotlinEnumEntries)
      ?: valueCode(defaultValue)
  }

  private fun parameterValidation(
    parameters: List<GeneratedOperationParameter>,
    validationPackage: String,
  ): CodeBlock? {
    if (KotlinTypeRegistry.Option.ValidationConstraints !in typeRegistry.options) return null
    val checked =
      parameters.filter {
        !it.isConstant &&
          (it.type.requiresCascadedValidation() || nativePayloads.name(it.type, validationPackage) != null)
      }
    if (checked.isEmpty()) return null
    return CodeBlock
      .builder()
      .add("{\n")
      .indent()
      .apply {
        checked.forEach { parameter ->
          val schema = nativePayloads.name(parameter.type, validationPackage)
          val nullable = parameter.shouldFilterNullValue
          if (nullable) beginControlFlow("%N?.let", parameter.name)
          add(
            "%T.request(%L",
            typeRegistry.beanValidationTypes.modelValidation,
            if (nullable) CodeBlock.of("it") else parameter.requestValueCode(),
          )
          schema?.let { add(", %T::class.java", it) }
          add(")\n")
          if (nullable) endControlFlow()
        }
      }.unindent()
      .add("}")
      .build()
  }

  private fun parametersCode(
    fieldName: String,
    parameters: List<GeneratedOperationParameter>,
  ): CodeBlock {
    val anyNullable = parameters.any { parameter -> parameter.shouldFilterNullValue }
    val builder = CodeBlock.builder().add("%L = mapOf(⇥\n", fieldName)

    parameters.forEachIndexed { index, parameter ->
      builder.add("%S to ", parameter.wireName)
      builder.add("%L", parameter.requestValueCode())

      if (index < parameters.size - 1) {
        builder.add(",\n")
      }
    }

    builder.add("⇤\n)%L", if (anyNullable) ".filterValues { it != null }" else "")
    return builder.build()
  }

  private fun GeneratedOperationParameter.requestValueCode(): CodeBlock =
    when {
      isConstant -> valueCode(constantValue)
      else -> CodeBlock.of("%N", name)
    }

  private fun GeneratedOperation.returnTypeName(response: GeneratedResponse?): TypeName =
    when {
      streaming?.kind == GeneratedStreaming.Kind.EVENT_SOURCE ->
        SUNDAY_EVENT_SOURCE.parameterizedBy(requestTypeVariable, responseTypeVariable)
      streaming?.kind == GeneratedStreaming.Kind.EVENT_STREAM -> {
        val eventType =
          if (streaming.eventMode == GeneratedStreaming.EventMode.DISCRIMINATED) {
            response?.type?.eventStreamCommonTypeName() ?: ANY
          } else {
            response?.type?.kotlinTypeName() ?: ANY
          }
        FLOW.parameterizedBy(eventType)
      }
      else ->
        when (exchange) {
          GeneratedExchange.REQUEST -> SUNDAY_REQUEST.parameterizedBy(requestTypeVariable)
          GeneratedExchange.RESPONSE -> SUNDAY_RESPONSE.parameterizedBy(responseTypeVariable)
          null ->
            when {
              isNullifyingOperation ->
                SUNDAY_NULLABLE_OPERATION.parameterizedBy(
                  requestBody?.kotlinTypeName()?.copy(nullable = false) ?: UNIT,
                  responseBodyTypeName(response),
                  requestTypeVariable,
                  responseTypeVariable,
                )
              requestBody.isKotlinStreamingRequestBody ->
                SUNDAY_STREAMING_OPERATION.parameterizedBy(
                  responseBodyTypeName(response),
                  requestTypeVariable,
                  responseTypeVariable,
                )
              else ->
                SUNDAY_OPERATION.parameterizedBy(
                  requestBody?.kotlinTypeName()?.copy(nullable = false) ?: UNIT,
                  responseBodyTypeName(response),
                  requestTypeVariable,
                  responseTypeVariable,
                )
            }
        }
    }

  private val GeneratedOperation.isNullifyingOperation: Boolean
    get() = nullify != null && exchange == null && streaming == null

  private fun responseBodyTypeName(response: GeneratedResponse?): TypeName =
    response
      ?.takeUnless { it.isNoContent }
      ?.type
      ?.kotlinTypeName()
      ?.copy(nullable = false)
      ?: UNIT

  private fun GeneratedTypeRef.problemTypeNameOrNull(): TypeName? = problemOrNull(apiIndex)?.typeName()

  private fun GeneratedOperation.eventStreamDecoder(response: GeneratedResponse?): CodeBlock =
    when (streaming?.eventMode) {
      GeneratedStreaming.EventMode.SIMPLE ->
        simpleEventStreamDecoder(response?.type?.kotlinTypeName() ?: ANY)
      GeneratedStreaming.EventMode.DISCRIMINATED ->
        discriminatedEventStreamDecoder(response?.type)
      null ->
        simpleEventStreamDecoder(response?.type?.kotlinTypeName() ?: ANY)
    }

  private fun simpleEventStreamDecoder(eventType: TypeName): CodeBlock =
    CodeBlock.of(
      "{ decoder, _, _, data, _ -> decoder.decode<%T>(data, %M<%T>()) }",
      eventType,
      TYPE_OF,
      eventType,
    )

  private fun discriminatedEventStreamDecoder(type: GeneratedTypeRef?): CodeBlock {
    val eventTypes =
      type
        ?.flattenedUnionTypes()
        .orEmpty()
        .filter { eventType ->
          eventType.kind == GeneratedTypeRef.Kind.NAMED
        }
    val builder = CodeBlock.builder()

    builder.add("{ decoder, event, _, data, logger ->\n")
    builder.indent()
    builder.add("when (event) {\n")
    builder.indent()

    eventTypes.forEach { eventType ->
      val eventTypeName = eventType.kotlinTypeName()
      builder.addStatement(
        "%S -> decoder.decode<%T>(data, %M<%T>())",
        eventType.discriminatorValue(),
        eventTypeName,
        TYPE_OF,
        eventTypeName,
      )
    }

    builder
      .add("else -> {\n")
      .indent()
      .addStatement("logger.error(\"Unknown event type, ignoring event: event=\$event\")")
      .addStatement("null")
      .unindent()
      .add("}\n")
      .unindent()
      .add("}\n")
      .unindent()
      .add("}")

    return builder.build()
  }

  private fun GeneratedTypeRef.eventStreamCommonTypeName(): TypeName {
    val eventTypes = flattenedUnionTypes().filter { eventType -> eventType.kind == GeneratedTypeRef.Kind.NAMED }
    val commonBase =
      eventTypes
        .mapNotNull { eventType -> eventType.modelOrNull(apiIndex)?.inherits?.firstOrNull() }
        .takeIf { inheritedTypes -> inheritedTypes.size == eventTypes.size }
        ?.distinctBy { inheritedType -> inheritedType.name to inheritedType.scope }
        ?.singleOrNull()

    return commonBase?.kotlinTypeName() ?: ANY
  }

  private fun GeneratedTypeRef.discriminatorValue(): String {
    val typeName = kotlinTypeName()
    return modelOrNull(apiIndex)?.discriminatorValue ?: (typeName as? ClassName)?.simpleName ?: typeName.toString()
  }

  private fun GeneratedProblem.typeName(): ClassName {
    val packageName =
      target("kotlinClient", "kotlin")?.modelPackageName
        ?: genError("No model package specified, one must be specified via options or in source IR")

    return ClassName(packageName, name.toUpperCamelCase())
  }

  private fun GeneratedOperationParameter.typeName(): TypeName = type.kotlinTypeName().copy(nullable = isNullable)

  private fun contentTypesCode(
    requestBody: GeneratedPayload,
    contentTypeParameter: GeneratedOperationParameter?,
  ): CodeBlock {
    contentTypeParameter?.selectedContentTypeCode()?.let { return it }
    val declared =
      requestBody.explicitContentTypes(defaultMediaTypes)
        ?: return CodeBlock.of("this.defaultContentTypes")
    if (declared.size > 1) {
      return CodeBlock.of(
        "%L.let { declared ->\n⇥(this.defaultContentTypes.filter(declared::contains) + declared).distinct()⇤\n}",
        mediaTypesArray(declared),
      )
    }
    return mediaTypesArray(declared)
  }

  private fun Iterable<GeneratedOperationParameter>.contentTypeParameterOrNull(): GeneratedOperationParameter? =
    firstOrNull { parameter ->
      parameter.location == GeneratedParameter.Location.HEADER &&
        parameter.wireName.equals("Content-Type", ignoreCase = true)
    }

  private fun GeneratedOperationParameter.selectedContentTypeCode(): CodeBlock? {
    val enumModel =
      type
        .modelOrNull(apiIndex)
        ?.takeIf { model -> model.kind == GeneratedModel.Kind.ENUM }
        ?: return null
    val entries = kotlinEnumEntries.entries(enumModel)
    if (entries.isEmpty()) {
      return null
    }
    if (enumModel.unknownValue != null) {
      return CodeBlock.of("listOf(%T.from(%N.wireValue))", MEDIA_TYPE, name)
    }

    return CodeBlock
      .builder()
      .add("listOf(when (%N) {\n", name)
      .indent()
      .apply {
        entries.forEach { entry ->
          addStatement("%T.%L -> %L", type.kotlinTypeName(), entry.name, mediaType(entry.value))
        }
      }.unindent()
      .add("})")
      .build()
  }

  private fun acceptTypesCode(response: GeneratedResponse?): CodeBlock =
    response
      .explicitAcceptTypes(defaultMediaTypes)
      ?.let(::mediaTypesArray)
      ?: CodeBlock.of("this.defaultAcceptTypes")

  private fun GeneratedPayload.kotlinTypeName(): TypeName =
    if (isKotlinStreamingRequestBody) {
      SUNDAY_STREAMING_BODY
    } else if (mediaTypes.firstOrNull() == "application/octet-stream") {
      BYTE_ARRAY
    } else {
      type.kotlinTypeName()
    }

  private val GeneratedPayload?.isKotlinStreamingRequestBody: Boolean
    get() = this?.streaming?.enabledFor(GenerationMode.Client) == true

  private fun GeneratedTypeRef.kotlinTypeName(): TypeName {
    val typeName =
      when (kind) {
        GeneratedTypeRef.Kind.SCALAR -> scalarTypeName()
        GeneratedTypeRef.Kind.NAMED -> namedTypeName()
        GeneratedTypeRef.Kind.ARRAY -> LIST.parameterizedBy(arguments.firstOrNull()?.kotlinTypeName() ?: STRING)
        GeneratedTypeRef.Kind.MAP -> MAP.parameterizedBy(STRING, arguments.firstOrNull()?.kotlinTypeName() ?: STRING)
        GeneratedTypeRef.Kind.UNION -> ANY
      }

    return typeName.copy(nullable = nullable)
  }

  private fun GeneratedTypeRef.scalarTypeName(): TypeName =
    kotlinIntegerScalarTypeName() ?: formattedScalarTypeName() ?: when (name) {
      "any" -> ANY
      "string" -> STRING
      "boolean" -> BOOLEAN
      "integer", "int32" -> INT
      "int64", "long" -> LONG
      "number", "double" -> DOUBLE
      "file" -> BYTE_ARRAY
      "nil" -> UNIT
      else -> STRING
    }

  private fun GeneratedTypeRef.formattedScalarTypeName(): TypeName? =
    when (format?.lowercase()?.ifBlank { null } ?: name.lowercase()) {
      "date",
      "full-date",
      "date-only",
      -> LocalDate::class.asTypeName()

      "time",
      "partial-time",
      "time-only",
      -> LocalTime::class.asTypeName()

      "datetime-only",
      "date-time-only",
      -> LocalDateTime::class.asTypeName()

      "datetime",
      "date-time",
      -> OffsetDateTime::class.asTypeName()

      "uuid" -> UUID::class.asTypeName()
      "uri", "url", "uri-reference", "iri", "iri-reference" -> URI::class.asTypeName()
      "byte", "binary" -> BYTE_ARRAY
      else -> null
    }

  private fun valueCode(value: Any?): CodeBlock =
    when (value) {
      null -> CodeBlock.of("null")
      is String -> CodeBlock.of("%S", value)
      is Boolean -> CodeBlock.of("%L", value)
      is Number -> CodeBlock.of("%L", value)
      is List<*> ->
        value
          .map(::valueCode)
          .joinToCode(prefix = "listOf(", separator = ", ", suffix = ")")
      is Map<*, *> -> {
        val entries =
          value.entries.map { (key, entryValue) ->
            CodeBlock.of("%S to %L", key.toString(), valueCode(entryValue))
          }
        entries.joinToCode(prefix = "mapOf(", separator = ", ", suffix = ")")
      }
      else -> CodeBlock.of("%S", value.toString())
    }

  private fun GeneratedTypeRef.namedTypeName(): TypeName {
    val model = modelOrNull(apiIndex)
    if (model?.target("kotlinClient", "kotlin")?.typeName != null) {
      return model.kotlinClassName()
    }
    if (model?.isFreeformObject == true) {
      return MAP.parameterizedBy(STRING, ANY)
    }

    if (model?.isObjectUnionSealedInterface == true) {
      return model.kotlinClassName()
    }

    if (model?.isAliasLike == true) {
      return model.aliasTypeName()
    }

    if (model != null) {
      return model.kotlinClassName()
    }

    val packageName =
      api.target("kotlinClient", "kotlin")?.modelPackageName
        ?: genError("No model package specified, one must be specified via options or in source IR")

    return ClassName(packageName, name.toUpperCamelCase())
  }

  private fun GeneratedModel.aliasTypeName(): TypeName =
    when (kind) {
      GeneratedModel.Kind.SCALAR_ALIAS ->
        aliases.singleOrNull()?.kotlinTypeName() ?: ANY

      GeneratedModel.Kind.ARRAY -> {
        val itemType = aliases.singleOrNull()?.kotlinTypeName() ?: STRING
        if (collection == GeneratedCollectionKind.SET) {
          SET.parameterizedBy(itemType)
        } else {
          LIST.parameterizedBy(itemType)
        }
      }

      GeneratedModel.Kind.MAP ->
        MAP.parameterizedBy(STRING, aliases.singleOrNull()?.kotlinTypeName() ?: STRING)

      GeneratedModel.Kind.UNION -> {
        val options = aliases.map { alias -> alias.kotlinTypeName() }.distinct()
        options.singleOrNull() ?: ANY
      }

      GeneratedModel.Kind.OBJECT,
      GeneratedModel.Kind.ENUM,
      -> kotlinClassName()
    }

  private fun GeneratedModel.kotlinClassName(): ClassName {
    val nested = nested
    if (nested != null) {
      val enclosingType =
        nested.enclosedIn?.modelOrNull(apiIndex)?.kotlinClassName()
          ?: genError("Nested model '$name' references unknown enclosing type '${nested.enclosedIn?.name}'")
      val nestedName = nested.name ?: genError("Nested model '$name' is missing a nested type name")
      return enclosingType.nestedClass(nestedName)
    }

    val scope = scope
    if (scope?.service != null) {
      val service =
        api.services.firstOrNull { service -> service.name == scope.service }
          ?: genError("No service found for scoped model $name")
      val servicePackageName =
        service.target("kotlinClient", "kotlin")?.packageName

          ?: genError("No service package specified, one must be specified via options or in source IR")

      val modelPackageName = target("kotlinClient", "kotlin")?.modelPackageName
      if (modelPackageName != null && modelPackageName != servicePackageName) {
        return ClassName(modelPackageName, scopedSimpleName())
      }
      // Problem classes belong to the model artifact, which must not depend on a service-owned union.
      if (kind == GeneratedModel.Kind.UNION && aliases.any { it.modelOrNull(apiIndex)?.isProblemModel() == true }) {
        return ClassName(modelPackageName ?: servicePackageName, service.typeSimpleName() + scopedSimpleName())
      }
      return ClassName(servicePackageName, service.typeSimpleName(), scopedSimpleName())
    }

    val target = target("kotlinClient", "kotlin")
    val explicitTypeName = target?.typeName
    if (explicitTypeName != null && "." in explicitTypeName) {
      return ClassName.bestGuess(explicitTypeName)
    }

    val packageName =
      target?.modelPackageName
        ?: genError("No model package specified, one must be specified via options or in source IR")
    val simpleName = explicitTypeName ?: name.toUpperCamelCase()
    return ClassName(packageName, simpleName)
  }

  private fun GeneratedModel.scopedSimpleName(): String {
    val baseName = name.toUpperCamelCase()
    val responseStatus = scope?.status
    return if (requiresResponseStatusInScopedName() && responseStatus != null) {
      baseName.withResponseStatus(responseStatus)
    } else {
      baseName
    }
  }

  private fun GeneratedModel.requiresResponseStatusInScopedName(): Boolean {
    val modelScope = scope ?: return false
    return modelScope.usage == GeneratedModelScope.Usage.RESPONSE_BODY &&
      modelScope.status != null &&
      api.models.count { candidate ->
        val candidateScope = candidate.scope
        candidate.name == name &&
          candidateScope != null &&
          candidateScope.service == modelScope.service &&
          candidateScope.operation == modelScope.operation &&
          candidateScope.usage == GeneratedModelScope.Usage.RESPONSE_BODY
      } > 1
  }

  private fun String.withResponseStatus(status: Int): String =
    if (endsWith("ResponseBody")) {
      removeSuffix("ResponseBody") + status + "ResponseBody"
    } else {
      this + status
    }

  private fun List<GeneratedTargetImplementationParameter>.toCodeParameters(): Array<Any> =
    map { parameter ->
      when (parameter.type) {
        "Type" -> ClassName.bestGuess(parameter.value)
        else -> parameter.value
      }
    }.toTypedArray()

  private val GeneratedModel.isFreeformObject: Boolean
    get() =
      kind == GeneratedModel.Kind.OBJECT &&
        !modelProperties.isClosed(this) &&
        properties.isEmpty() &&
        patternProperties.isEmpty() &&
        discriminatorMappings.isEmpty() &&
        !hasInheritors &&
        inherits.isEmpty()

  private val GeneratedModel.isObjectUnionSealedInterface: Boolean
    get() =
      kind == GeneratedModel.Kind.UNION &&
        (aliases.size >= 2 || (aliases.isNotEmpty() && discriminatorFallbacks.containsKey(this))) &&
        unionCaseModels().size == aliases.size

  private fun GeneratedModel.unionCaseModels(): List<GeneratedModel> =
    aliases
      .mapNotNull { alias -> alias.modelOrNull(apiIndex) }
      .filter { model -> model.kind == GeneratedModel.Kind.OBJECT }

  private fun GeneratedModel.directUnionSupertypes(): List<GeneratedModel> =
    api.models.filter { union ->
      val cases =
        union
          .takeIf { model -> model.isObjectUnionSealedInterface }
          ?.unionCaseModels()
          .orEmpty()
      this in cases && union.usesDirectUnionCases(union.kotlinClassName(), cases)
    }

  private val GeneratedModel.discriminatorMappingUnionSupertypes: List<GeneratedModel>
    get() = discriminatorMappingUnions.supertypesOf(this)

  private val GeneratedModel.inheritedDiscriminatorMappingUnionSupertypes: List<GeneratedModel>
    get() = discriminatorMappingUnions.inheritedSupertypesOf(this)

  private val GeneratedModel.isDiscriminatorMappingUnionInterface: Boolean
    get() = discriminatorMappingUnions.isUnion(this)

  private fun GeneratedModel.usesDirectUnionCases(
    unionTypeName: ClassName,
    cases: List<GeneratedModel>,
  ): Boolean = cases.all { model -> model.kotlinClassName().packageName == unionTypeName.packageName }

  private val GeneratedModel.hasInheritors: Boolean
    get() = directInheritors.isNotEmpty()

  private val GeneratedModel.directInheritors: List<GeneratedModel>
    get() =
      api.models.filter { model ->
        model.inherits.any { inherited -> inherited.modelOrNull(apiIndex) == this }
      }

  private val GeneratedModel.hasDiscriminatorFallbackSubclass: Boolean
    get() =
      typeRegistry.options.contains(KotlinTypeRegistry.Option.JacksonAnnotations) &&
        discriminatorFallbacks.containsKey(this)

  private val GeneratedModel.canGenerateSealedDiscriminatorFallbackHierarchy: Boolean
    get() =
      hasDiscriminatorFallbackSubclass &&
        directInheritors.all { inheritor ->
          inheritor.kotlinClassName().packageName == kotlinClassName().packageName
        }

  private fun GeneratedModel.unionCaseTypeName(unionTypeName: ClassName): ClassName =
    unionTypeName.nestedClass("${name.toUpperCamelCase()}Value")

  private fun GeneratedModel.inheritedModelProperties(): List<GeneratedModelProperty> =
    modelProperties.fields(this).filter { it.inherited }.map { it.storage }

  private fun GeneratedModel.localModelProperties(
    inheritedProperties: List<GeneratedModelProperty>,
    allowOverrides: Boolean = false,
  ): List<GeneratedModelProperty> {
    if (allowOverrides) {
      return properties
    }
    val inheritedWireNames = inheritedProperties.map { property -> property.wireName }.toSet()
    return properties.filterNot { property -> property.wireName in inheritedWireNames }
  }

  private fun List<GeneratedModelProperty>.withoutOverridesFrom(
    properties: List<GeneratedModelProperty>,
  ): List<GeneratedModelProperty> {
    val overrideWireNames = properties.map { property -> property.wireName }.toSet()
    return filterNot { property -> property.wireName in overrideWireNames }
  }

  private data class UnionDiscriminator(
    val wireName: String,
    val cases: List<UnionDiscriminatorCase>,
  )

  private data class UnionDiscriminatorCase(
    val value: String,
    val model: GeneratedModel,
  )

  private fun GeneratedModel.unionDiscriminator(cases: List<GeneratedModel>): UnionDiscriminator? =
    explicitUnionDiscriminator(cases) ?: inheritedUnionDiscriminator(cases)

  private fun GeneratedModel.explicitUnionDiscriminator(cases: List<GeneratedModel>): UnionDiscriminator? {
    val discriminatorName = discriminator ?: return null
    if (discriminatorMappings.isEmpty()) {
      return null
    }

    val mappedCases =
      discriminatorMappings.mapNotNull { (value, typeRef) ->
        val model = typeRef.modelOrNull(apiIndex)?.takeIf { candidate -> candidate in cases } ?: return@mapNotNull null
        UnionDiscriminatorCase(value, model)
      }
    if (mappedCases.size != cases.size) {
      return null
    }

    val wireName =
      cases.firstNotNullOfOrNull { model -> model.discriminatorPropertyOrNull(discriminatorName)?.wireName }
        ?: discriminatorName
    return UnionDiscriminator(wireName, mappedCases)
  }

  private fun GeneratedModel.inheritedUnionDiscriminator(cases: List<GeneratedModel>): UnionDiscriminator? {
    val discriminatorName = cases.firstNotNullOfOrNull { model -> model.discriminatorNameOrNull() } ?: return null
    if (
      cases.any { model ->
        model.discriminatorNameOrNull() != discriminatorName ||
          model.discriminatorValue == null
      }
    ) {
      return null
    }
    val wireName =
      cases.firstNotNullOfOrNull { model -> model.discriminatorPropertyOrNull(discriminatorName)?.wireName }
        ?: discriminatorName
    val mappedCases =
      cases.mapNotNull { model ->
        UnionDiscriminatorCase(model.discriminatorValue ?: return@mapNotNull null, model)
      }
    return UnionDiscriminator(wireName, mappedCases)
  }

  private fun GeneratedModel.discriminatorPropertyOrNull(
    discriminator: String? = discriminatorNameOrNull(),
  ): GeneratedModelProperty? {
    discriminator ?: return null
    return properties.firstOrNull { property -> property.name == discriminator }
      ?: inherits.firstNotNullOfOrNull { inherited ->
        inherited
          .modelOrNull(apiIndex)
          ?.discriminatorPropertyOrNull(discriminator)
      }
  }

  private fun GeneratedModel.discriminatorNameOrNull(): String? =
    discriminator
      ?: inherits.firstNotNullOfOrNull { inherited -> inherited.modelOrNull(apiIndex)?.discriminatorNameOrNull() }

  private fun GeneratedModel.externalDiscriminatorNameOrNull(): String? =
    api.models.firstNotNullOfOrNull { model ->
      model.properties.firstNotNullOfOrNull { property ->
        property.externalDiscriminator.takeIf { property.type.name == name }
      }
    }

  private val GeneratedModelProperty.wireName: String
    get() = serializationName ?: name

  private val GeneratedModel.isAliasLike: Boolean
    get() =
      (kind == GeneratedModel.Kind.SCALAR_ALIAS && !nominal) ||
        kind == GeneratedModel.Kind.ARRAY ||
        kind == GeneratedModel.Kind.MAP ||
        (kind == GeneratedModel.Kind.UNION && !isObjectUnionSealedInterface && nominalTypes.branches(this).isEmpty())

  private fun mediaTypesArray(mimeTypes: List<String>): CodeBlock = mediaTypesArray(*mimeTypes.toTypedArray())

  private fun mediaTypesArray(vararg mimeTypes: String): CodeBlock =
    mimeTypes
      .distinct()
      .map(::mediaType)
      .joinToCode(prefix = "listOf(", separator = ", ", suffix = ")")

  private fun mediaType(value: String): CodeBlock =
    when (value) {
      "text/plain" -> CodeBlock.of("%T.Plain", MEDIA_TYPE)
      "text/html" -> CodeBlock.of("%T.HTML", MEDIA_TYPE)
      "application/json" -> CodeBlock.of("%T.JSON", MEDIA_TYPE)
      "application/yaml" -> CodeBlock.of("%T.YAML", MEDIA_TYPE)
      "application/cbor" -> CodeBlock.of("%T.CBOR", MEDIA_TYPE)
      "application/octet-stream" -> CodeBlock.of("%T.OctetStream", MEDIA_TYPE)
      "text/event-stream" -> CodeBlock.of("%T.EventStream", MEDIA_TYPE)
      "application/x-www-form-urlencoded" -> CodeBlock.of("%T.WWWFormUrlEncoded", MEDIA_TYPE)
      "application/problem+json" -> CodeBlock.of("%T.Problem", MEDIA_TYPE)
      "application/x-x509-ca-cert" -> CodeBlock.of("%T.X509CACert", MEDIA_TYPE)
      "application/x-x509-user-cert" -> CodeBlock.of("%T.X509UserCert", MEDIA_TYPE)
      "application/json-patch+json" -> CodeBlock.of("%T.JsonPatch", MEDIA_TYPE)
      "application/merge-patch+json" -> CodeBlock.of("%T.MergePatch", MEDIA_TYPE)
      else -> CodeBlock.of("MediaType.from(%S)", value)
    }

  private companion object {
    val SUNDAY_OPERATION_FUNCTION = MemberName("io.outfoxx.sunday", "operation", isExtension = true)
    val SUNDAY_NULLABLE_OPERATION_FUNCTION = MemberName("io.outfoxx.sunday", "nullableOperation", isExtension = true)
    val BROKER_DECODE_DELIVERIES = MemberName("io.outfoxx.sunday.broker", "decodeDeliveries", isExtension = true)
    val TYPE_OF = MemberName("kotlin.reflect", "typeOf")
    val asyncApiOperationMethods = setOf("PUBLISH", "SUBSCRIBE")
    val baseProblemProperties = setOf("type", "title", "status", "detail", "instance")
  }
}
