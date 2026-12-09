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

import com.damnhandy.uri.template.UriTemplate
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
import com.squareup.kotlinpoet.MAP
import com.squareup.kotlinpoet.NameAllocator
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.ParameterizedTypeName
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.SET
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.UNIT
import com.squareup.kotlinpoet.asTypeName
import com.squareup.kotlinpoet.joinToCode
import io.outfoxx.sunday.generator.GenerationMode.Client
import io.outfoxx.sunday.generator.GenerationMode.Server
import io.outfoxx.sunday.generator.PayloadUse
import io.outfoxx.sunday.generator.common.HttpStatus
import io.outfoxx.sunday.generator.genError
import io.outfoxx.sunday.generator.ir.GeneratedApi
import io.outfoxx.sunday.generator.ir.GeneratedCollectionKind
import io.outfoxx.sunday.generator.ir.GeneratedExceptionRef
import io.outfoxx.sunday.generator.ir.GeneratedJaxrsRestClient
import io.outfoxx.sunday.generator.ir.GeneratedModel
import io.outfoxx.sunday.generator.ir.GeneratedModelProperty
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedParameter
import io.outfoxx.sunday.generator.ir.GeneratedPatchModels
import io.outfoxx.sunday.generator.ir.GeneratedPayload
import io.outfoxx.sunday.generator.ir.GeneratedPolicyValues
import io.outfoxx.sunday.generator.ir.GeneratedProblem
import io.outfoxx.sunday.generator.ir.GeneratedQuarkusSecurityBinding
import io.outfoxx.sunday.generator.ir.GeneratedResponse
import io.outfoxx.sunday.generator.ir.GeneratedSecurityScheme
import io.outfoxx.sunday.generator.ir.GeneratedServer
import io.outfoxx.sunday.generator.ir.GeneratedService
import io.outfoxx.sunday.generator.ir.GeneratedSseServerResponseMode
import io.outfoxx.sunday.generator.ir.GeneratedStreaming
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.GeneratedZanzibarJwtUserSource
import io.outfoxx.sunday.generator.ir.GeneratedZanzibarUserSource
import io.outfoxx.sunday.generator.ir.allowsHttpSubscriptions
import io.outfoxx.sunday.generator.ir.allowsUnknown
import io.outfoxx.sunday.generator.ir.emit.GeneratedApiIndex
import io.outfoxx.sunday.generator.ir.emit.GeneratedDiscriminatorFallback
import io.outfoxx.sunday.generator.ir.emit.GeneratedEndpointPolicy
import io.outfoxx.sunday.generator.ir.emit.GeneratedModelProperties
import io.outfoxx.sunday.generator.ir.emit.GeneratedNominalTypes
import io.outfoxx.sunday.generator.ir.emit.GeneratedOperationParameter
import io.outfoxx.sunday.generator.ir.emit.clientSecurity
import io.outfoxx.sunday.generator.ir.emit.contextParameters
import io.outfoxx.sunday.generator.ir.emit.discriminatorFallbackOrNull
import io.outfoxx.sunday.generator.ir.emit.effectiveAuth
import io.outfoxx.sunday.generator.ir.emit.enabledFor
import io.outfoxx.sunday.generator.ir.emit.endpointAuthentication
import io.outfoxx.sunday.generator.ir.emit.endpointSecurityPolicy
import io.outfoxx.sunday.generator.ir.emit.endpointSecurityProviders
import io.outfoxx.sunday.generator.ir.emit.endpointSecuritySchemes
import io.outfoxx.sunday.generator.ir.emit.externalDiscriminatorFallbackOrNull
import io.outfoxx.sunday.generator.ir.emit.flattenedUnionTypes
import io.outfoxx.sunday.generator.ir.emit.hasEnabledPolicies
import io.outfoxx.sunday.generator.ir.emit.hasStatusPredicates
import io.outfoxx.sunday.generator.ir.emit.isAsynchronous
import io.outfoxx.sunday.generator.ir.emit.isNoContent
import io.outfoxx.sunday.generator.ir.emit.isNullableParameter
import io.outfoxx.sunday.generator.ir.emit.isReactive
import io.outfoxx.sunday.generator.ir.emit.jsonBodyEnabled
import io.outfoxx.sunday.generator.ir.emit.modelOrNull
import io.outfoxx.sunday.generator.ir.emit.operationParameterViews
import io.outfoxx.sunday.generator.ir.emit.orderedDefaultMediaTypes
import io.outfoxx.sunday.generator.ir.emit.primarySuccessResponse
import io.outfoxx.sunday.generator.ir.emit.problemOrNull
import io.outfoxx.sunday.generator.ir.emit.referencedProblems
import io.outfoxx.sunday.generator.ir.emit.referencedSchemaProblems
import io.outfoxx.sunday.generator.ir.emit.resolvedTypeUri
import io.outfoxx.sunday.generator.ir.emit.sseEnabled
import io.outfoxx.sunday.generator.ir.emit.target
import io.outfoxx.sunday.generator.ir.emit.validateSchemaProblemResponses
import io.outfoxx.sunday.generator.ir.emit.withLocation
import io.outfoxx.sunday.generator.ir.mergeWith
import io.outfoxx.sunday.generator.ir.orInvocation
import io.outfoxx.sunday.generator.ir.resolveProblemUris
import io.outfoxx.sunday.generator.kotlin.KotlinTypeRegistry.Option.ImplementModel
import io.outfoxx.sunday.generator.kotlin.KotlinTypeRegistry.Option.JacksonAnnotations
import io.outfoxx.sunday.generator.kotlin.KotlinTypeRegistry.Option.ValidationConstraints
import io.outfoxx.sunday.generator.kotlin.utils.BeanValidationTypes
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_DESERIALIZATION_CONTEXT
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_CREATOR
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_DESERIALIZE
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_DESERIALIZER
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_DESERIALIZER_NONE
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_IGNORE
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_INCLUDE
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_JSON_INCLUDE_INCLUDE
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
import io.outfoxx.sunday.generator.kotlin.utils.JACKSON_NAMED_TYPE
import io.outfoxx.sunday.generator.kotlin.utils.JSON_NODE
import io.outfoxx.sunday.generator.kotlin.utils.JaxRsTypes
import io.outfoxx.sunday.generator.kotlin.utils.KotlinDiscriminatorMappingUnionGenerator
import io.outfoxx.sunday.generator.kotlin.utils.KotlinEnumEntriesResolver
import io.outfoxx.sunday.generator.kotlin.utils.KotlinModelConstraints
import io.outfoxx.sunday.generator.kotlin.utils.KotlinModelDefaults
import io.outfoxx.sunday.generator.kotlin.utils.KotlinNativePayloads
import io.outfoxx.sunday.generator.kotlin.utils.KotlinNativeSchema
import io.outfoxx.sunday.generator.kotlin.utils.KotlinNominalTypes
import io.outfoxx.sunday.generator.kotlin.utils.KotlinOneOfSelection
import io.outfoxx.sunday.generator.kotlin.utils.KotlinPolicyAnnotations
import io.outfoxx.sunday.generator.kotlin.utils.KotlinPolicyGuards
import io.outfoxx.sunday.generator.kotlin.utils.KotlinProblemLibrary
import io.outfoxx.sunday.generator.kotlin.utils.MULTI
import io.outfoxx.sunday.generator.kotlin.utils.OBJECT_MAPPER
import io.outfoxx.sunday.generator.kotlin.utils.OPERATION_RESPONSE
import io.outfoxx.sunday.generator.kotlin.utils.PATCH
import io.outfoxx.sunday.generator.kotlin.utils.PATCH_OP
import io.outfoxx.sunday.generator.kotlin.utils.QUARKUS_HTTP_PROBLEM
import io.outfoxx.sunday.generator.kotlin.utils.RXOBSERVABLE2
import io.outfoxx.sunday.generator.kotlin.utils.RXOBSERVABLE3
import io.outfoxx.sunday.generator.kotlin.utils.RXSINGLE2
import io.outfoxx.sunday.generator.kotlin.utils.RXSINGLE3
import io.outfoxx.sunday.generator.kotlin.utils.SUNDAY_HTTP_PROBLEM
import io.outfoxx.sunday.generator.kotlin.utils.UNI
import io.outfoxx.sunday.generator.kotlin.utils.UPDATE_OP
import io.outfoxx.sunday.generator.kotlin.utils.VERTX_MUTINY_BUFFER
import io.outfoxx.sunday.generator.kotlin.utils.ZALANDO_ABSTRACT_THROWABLE_PROBLEM
import io.outfoxx.sunday.generator.kotlin.utils.ZALANDO_EXCEPTIONAL
import io.outfoxx.sunday.generator.kotlin.utils.ZALANDO_STATUS
import io.outfoxx.sunday.generator.kotlin.utils.ZALANDO_THROWABLE_PROBLEM
import io.outfoxx.sunday.generator.kotlin.utils.addAnnotation
import io.outfoxx.sunday.generator.kotlin.utils.addKotlinPatchHelpers
import io.outfoxx.sunday.generator.kotlin.utils.addModelDecodingDefaults
import io.outfoxx.sunday.generator.kotlin.utils.addModelValueEquality
import io.outfoxx.sunday.generator.kotlin.utils.addNativeModelGraphs
import io.outfoxx.sunday.generator.kotlin.utils.addOpenModelProperties
import io.outfoxx.sunday.generator.kotlin.utils.addQuarkusHttpProblemAlias
import io.outfoxx.sunday.generator.kotlin.utils.addQuarkusProblemExtensions
import io.outfoxx.sunday.generator.kotlin.utils.addSundayProblemCreator
import io.outfoxx.sunday.generator.kotlin.utils.addZalandoProblemExtensions
import io.outfoxx.sunday.generator.kotlin.utils.kotlinFallbackTypeSpec
import io.outfoxx.sunday.generator.kotlin.utils.kotlinIdentifierName
import io.outfoxx.sunday.generator.kotlin.utils.kotlinIntegerScalarTypeName
import io.outfoxx.sunday.generator.kotlin.utils.kotlinTypeName
import io.outfoxx.sunday.generator.kotlin.utils.rawType
import io.outfoxx.sunday.generator.kotlin.utils.tolerantEnumTypeSpec
import io.outfoxx.sunday.generator.outputOrigin
import io.outfoxx.sunday.generator.requireBrokerServicesSupported
import io.outfoxx.sunday.generator.utils.GeneratedProperties
import io.outfoxx.sunday.generator.utils.equalsInAnyOrder
import io.outfoxx.sunday.generator.utils.toLowerCamelCase
import io.outfoxx.sunday.generator.utils.toUpperCamelCase
import java.net.URI
import java.security.Principal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID
import java.util.concurrent.CompletionStage

/**
 * Kotlin/JAX-RS service generator backed by Sunday IR.
 */
class KotlinJAXRSIrGenerator(
  sourceApi: GeneratedApi,
  private val typeRegistry: KotlinTypeOutputRegistry,
  private val options: KotlinJAXRSOptions,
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
      beanValidationTypes.takeIf {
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
      jacksonAnnotations = typeRegistry.options.contains(JacksonAnnotations),
      typeName = { model -> model.kotlinClassName() },
      isSundayProblem = { typeRegistry.problemLibrary == KotlinProblemLibrary.SUNDAY && it.isProblemModel() },
      commonValidation = { model ->
        beanValidationTypes.takeIf {
          typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints) &&
            modelProperties.hasUnionCommonRules(model)
        }
      },
    )
  }
  private val kotlinEnumEntries = KotlinEnumEntriesResolver()
  private val generationMode = typeRegistry.generationMode
  private val reactiveDefault = options.reactiveResponseType != null && !options.coroutineServiceMethods
  private val reactiveResponseType =
    if (options.quarkus) {
      UNI
    } else {
      options.reactiveResponseType?.let { ClassName.bestGuess(it) }
    }
  private val beanValidationTypes =
    if (
      options.quarkus ||
      typeRegistry.options.contains(KotlinTypeRegistry.Option.UseJakartaPackages)
    ) {
      BeanValidationTypes.JAKARTA
    } else {
      BeanValidationTypes.JAVAX
    }
  private val jaxRsTypes: JaxRsTypes =
    if (options.quarkus) {
      JaxRsTypes.QUARKUS
    } else if (typeRegistry.options.contains(KotlinTypeRegistry.Option.UseJakartaPackages)) {
      JaxRsTypes.JAKARTA
    } else {
      JaxRsTypes.JAVAX
    }

  private val policyGuards = linkedMapOf<ClassName, KotlinPolicyGuards>()
  private val clientSecurityGenerators = linkedMapOf<String, KotlinQuarkusClientSecurity>()
  private val selectedServers = linkedMapOf<String, GeneratedServer>()
  private val nativeClientServices = linkedSetOf<String>()
  private val selectedProfiles = linkedMapOf<String, String>()

  private fun clientContext(service: GeneratedService) =
    options.generationContext(Client).let { context ->
      context.copy(profile = context.profile ?: selectedProfiles[service.name])
    }

  private fun selectedClientSecurity(
    service: GeneratedService,
    operation: GeneratedOperation,
  ) = api.clientSecurity(
    service,
    if (service.name in nativeClientServices) {
      operation.copy(auth = operation.serverAuth[selectedServers[service.name]?.name] ?: operation.auth)
    } else {
      operation
    },
    clientContext(service),
  )

  private fun configureNativeResources(services: List<GeneratedService>) {
    if (!options.quarkus) return
    val context = options.generationContext(generationMode)
    val configuration = api.quarkusConfig?.resolve(context) { first, second -> first.merge(second) }
    require(generationMode == Client || configuration?.server == null) { "Quarkus server selection is client-only" }
    val values = (if (generationMode == Client) emptyMap() else configuration?.properties.orEmpty()).toMutableMap()
    values.forEach { (key, value) -> KotlinQuarkusProperties.global(key, value, generationMode) }
    if (generationMode == Client) {
      services.forEach { service ->
        if (api.quarkusConfig == null && !service.hasNativeClientBindings()) return@forEach
        val candidates = service.servers.ifEmpty { api.servers }
        val selector = configuration?.server
        val initialServer =
          if (selector != null) {
            candidates.firstOrNull { it.name == selector } ?: selector.toIntOrNull()?.let { candidates.getOrNull(it) }
              ?: genError("Invalid native server selector '$selector' for '${service.name}'")
          } else {
            candidates.firstOrNull {
              it.securityProfile == null ||
                context.profile == null ||
                it.securityProfile == context.profile
            }
          }
        if (initialServer != null) {
          require(
            context.profile == null ||
              initialServer.securityProfile == null ||
              context.profile == initialServer.securityProfile,
          ) {
            "Native server '${initialServer.name ?: initialServer.url}' conflicts with selected security profile '${context.profile}'"
          }
          selectedServers[service.name] = initialServer
          initialServer.securityProfile?.let { selectedProfiles[service.name] = it }
        }
        val effectiveConfiguration =
          api.quarkusConfig?.resolve(
            clientContext(service),
          ) { first, second -> first.merge(second) }
        val selected =
          effectiveConfiguration?.server?.takeIf { it != selector }?.let { profileSelector ->
            val alternative =
              candidates.firstOrNull { it.name == profileSelector }
                ?: profileSelector.toIntOrNull()?.let { candidates.getOrNull(it) }
                ?: genError("Invalid native server selector '$profileSelector' for '${service.name}'")
            require(
              alternative.securityProfile == null || alternative.securityProfile == clientContext(service).profile,
            ) {
              "Native server selector '$profileSelector' changes the selected security profile"
            }
            selectedServers[service.name] = alternative
            alternative
          } ?: initialServer
        effectiveConfiguration?.properties?.forEach { (key, value) ->
          KotlinQuarkusProperties.global(key, value, Client)
        }
        GeneratedProperties.merge(
          values,
          effectiveConfiguration?.properties.orEmpty(),
          "${api.source.location}: ${service.name}",
        )
        val native =
          service.operations.any { operation ->
            val selectedOperation = operation.copy(auth = operation.serverAuth[selected?.name] ?: operation.auth)
            val security = api.clientSecurity(service, selectedOperation, clientContext(service))
            // Public operations still use their native client's selected server and base URL.
            security == null ||
              security.bindings.values.any {
                it.quarkus?.mode in
                  setOf(
                    GeneratedQuarkusSecurityBinding.Mode.ACQUIRE,
                    GeneratedQuarkusSecurityBinding.Mode.PROPAGATE,
                    GeneratedQuarkusSecurityBinding.Mode.EXCHANGE,
                  )
              }
          }
        if (native || effectiveConfiguration != null) {
          require(selected != null || candidates.isEmpty()) {
            "No native server matches profile '${context.profile}' for '${service.name}'"
          }
          nativeClientServices.add(service.name)
          if (selected != null) {
            var url = selected.url
            selected.variables.forEach { variable ->
              val wire = variable.serializationName ?: variable.name
              val value = variable.defaultValue?.toString() ?: "${'$'}{sunday.server.${service.name}.$wire}"
              url = url.replace("{$wire}", value)
            }
            val key =
              api.jaxrs
                ?.restClient
                .mergeWith(service.jaxrs?.restClient)
                ?.configKey
                ?: serviceTypeName(service).canonicalName
            val property = "quarkus.rest-client.\"$key\".url"
            if (property !in effectiveConfiguration?.properties.orEmpty()) {
              GeneratedProperties.merge(
                values,
                mapOf(property to url),
                "${api.source.location}: ${service.name}",
              )
            }
          }
        }
      }
      if (options.aggregateServices && services.size > 1 && nativeClientServices.isNotEmpty()) {
        val urls =
          services
            .mapNotNull { service ->
              val key =
                api.jaxrs
                  ?.restClient
                  .mergeWith(service.jaxrs?.restClient)
                  ?.configKey
                  ?: serviceTypeName(service).canonicalName
              values["quarkus.rest-client.\"$key\".url"]
            }.distinct()
        require(urls.size <= 1) { "Native aggregate REST client requires compatible selected server URLs" }
        urls.singleOrNull()?.let { url ->
          val key = api.jaxrs?.restClient?.configKey ?: aggregateServiceTypeName().canonicalName
          GeneratedProperties.merge(
            values,
            mapOf(
              "quarkus.rest-client.\"$key\".url" to url,
            ),
            api.source.location,
          )
        }
        nativeClientServices.addAll(services.map { it.name })
      }
    }
    val metadata = typeRegistry.applicationMetadata
    if (values.isNotEmpty() &&
      metadata.enabled &&
      (if (generationMode == Client) metadata.clientConfiguration else metadata.serverConfiguration)
    ) {
      val path =
        if (generationMode ==
          Client
        ) {
          metadata.clientConfigurationFileName
        } else {
          metadata.serverConfigurationFileName
        }
      typeRegistry.addProperties(path, values, api.source.location)
    }
  }

  private fun GeneratedService.hasNativeClientBindings(): Boolean {
    val modes =
      setOf(
        GeneratedQuarkusSecurityBinding.Mode.ACQUIRE,
        GeneratedQuarkusSecurityBinding.Mode.PROPAGATE,
        GeneratedQuarkusSecurityBinding.Mode.EXCHANGE,
      )
    return operations.any { operation ->
      (listOfNotNull(api.effectiveAuth(this, operation)) + operation.serverAuth.values).any { auth ->
        auth.securitySchemes.any { scheme ->
          scheme.bindings?.mapNotNull { it.quarkus?.takeIf { native -> native.mode in modes } } != null
        } ||
          auth.selection?.mapNotNull { selection ->
            selection.takeIf { it.bindings.values.any { binding -> binding.quarkus?.mode in modes } }
          } != null
      }
    }
  }

  private fun GeneratedService.hasClientSecurityBindings(): Boolean =
    operations.any { operation ->
      api.effectiveAuth(this, operation)?.let { auth ->
        auth.selection != null || auth.securitySchemes.any { it.bindings != null }
      } == true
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
   * Generates Kotlin/JAX-RS service types from IR and registers them in the type registry.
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

    options.requireBrokerServicesSupported("Kotlin/JAX-RS")
    if (options.resourceAdapters && generationMode != Server) {
      genError("Kotlin/JAX-RS resource adapters require server mode")
    }
    if (options.enforceSecuritySchemes && !options.resourceAdapters) {
      genError("Kotlin/JAX-RS security scheme enforcement requires resource adapters")
    }
    if (options.enforceSecuritySchemes && options.explicitSecurityParameters) {
      genError("Security scheme enforcement extracts credentials separately; disable explicit security parameters")
    }
    val services = api.jaxRsServices()
    configureNativeResources(services)

    generateModelTypes()
    generateProblemTypes(services)
    generateZanzibarUserExtractorType(services)

    val serviceTypes =
      services.map { service ->
        GeneratedJaxRsService(
          service = service,
          typeName = serviceTypeName(service),
          subresourcePath =
            if (options.aggregateServices && services.size > 1) {
              service.subresourcePath() ?: "/"
            } else {
              null
            },
        )
      }

    generateOptionalBodySupport(serviceTypes)
    val securityPolicies = securityPolicies(serviceTypes)
    val securityGenerators =
      if (!options.quarkus) {
        securityPolicies.mapValues { (packageName, policies) ->
          KotlinJAXRSSecurityGenerator(ClassName(packageName, "OpenAPISecurity"), jaxRsTypes).also { generator ->
            typeRegistry.addServiceType(
              generator.typeName,
              generator.generate(policies.endpointSecuritySchemes(), policies.endpointSecurityProviders()),
            )
          }
        }
      } else {
        emptyMap()
      }
    val quarkusSecurityGenerators =
      if (options.quarkus) {
        securityPolicies.mapValues { (packageName, policies) ->
          KotlinQuarkusSecurityGenerator(ClassName(packageName, "OpenAPISecurity"), policies).also { generator ->
            generator.generate().forEach { (name, type) -> typeRegistry.addServiceType(name, type) }
            generator.register(typeRegistry)
          }
        }
      } else {
        emptyMap()
      }

    serviceTypes.forEach { service ->
      generateServiceType(
        service,
        securityGenerators[service.typeName.packageName],
        quarkusSecurityGenerators[service.typeName.packageName],
      )
    }

    generateAggregateService(serviceTypes)
    clientSecurityGenerators.values.forEach { it.register(typeRegistry) }
  }

  private fun securityPolicies(serviceTypes: List<GeneratedJaxRsService>): Map<String, List<GeneratedEndpointPolicy>> =
    if (options.enforceSecuritySchemes) {
      serviceTypes.groupBy { it.typeName.packageName }.mapValues { (_, group) ->
        group.flatMap { service ->
          service.service.operations.mapNotNull { operation ->
            api.endpointSecurityPolicy(service.service, operation, options.generationContext(Server))
          }
        }
      }
    } else {
      emptyMap()
    }

  private fun generateAggregateService(serviceTypes: List<GeneratedJaxRsService>) {
    if (options.aggregateServices && serviceTypes.size > 1) {
      val aggregateTypeName = aggregateServiceTypeName()
      if (serviceTypes.any { service -> service.typeName == aggregateTypeName }) {
        genError(
          "Cannot generate Kotlin/JAX-RS aggregate service '$aggregateTypeName' because it matches a generated service",
        )
      }
      val aggregateType = generateAggregateServiceType(aggregateTypeName, serviceTypes)
      if (options.resourceAdapters) {
        val adapter = KotlinJAXRSResourceAdapterGenerator(jaxRsTypes, options.quarkus)
        typeRegistry.addServiceType(
          adapter.resourceTypeName(aggregateTypeName),
          adapter.aggregateResource(aggregateTypeName, aggregateType.build()),
        )
      } else {
        typeRegistry.addServiceType(aggregateTypeName, aggregateType)
      }
    }
  }

  private val optionalBodySupportNames = mutableMapOf<String, ClassName>()

  private val reservedHelperTypes by lazy {
    buildList {
      val services = api.jaxRsServices()
      // Unreferenced problems may be unplaced; reserving names must not require emitting them.
      addAll(
        api.problems.filter { it.target(preferredTargetId, "kotlin")?.modelPackageName != null }.map { it.typeName() },
      )
      addAll(services.map { serviceTypeName(it) })
      if (options.aggregateServices && services.size > 1) add(aggregateServiceTypeName())
    }
  }

  private fun generateOptionalBodySupport(services: List<GeneratedJaxRsService>) {
    services
      .filter { service -> service.service.operations.any { it.requestBody?.rejectsSuppliedNull() == true } }
      .groupBy { it.typeName.packageName }
      .forEach { (packageName, consumers) ->
        val names = NameAllocator()
        (api.models.map { it.kotlinClassName() } + reservedHelperTypes)
          .filter { it.packageName == packageName }
          .map { it.topLevelClassName().simpleName }
          .distinct()
          .forEach { names.newName(it) }
        val name = ClassName(packageName, names.newName("OptionalBodySupport"))
        optionalBodySupportNames[packageName] = name
        typeRegistry.outputOwnership.bindShared(name, consumers.map { it.service.outputOrigin(api) })
        typeRegistry.addServiceType(name, KotlinJAXRSOptionalBodyReader.support(name, jaxRsTypes))
      }
  }

  private fun generateServiceType(
    service: GeneratedJaxRsService,
    securityGenerator: KotlinJAXRSSecurityGenerator?,
    quarkusSecurityGenerator: KotlinQuarkusSecurityGenerator?,
  ) = typeRegistry.outputOwnership.within(service.service.outputOrigin(api)) {
    val serviceType = service.service.serviceType(service.typeName, service.subresourcePath)
    if (service.service.operations.any { it.requestBody?.rejectsSuppliedNull() == true }) {
      typeRegistry.addServiceType(
        KotlinJAXRSOptionalBodyReader.typeName(service.typeName),
        KotlinJAXRSOptionalBodyReader.generate(
          service.typeName,
          jaxRsTypes,
          service.service.operations.any {
            it.requestBody?.rejectsSuppliedNull() == true && it.jaxrs?.jsonBodyEnabled(generationMode) == true
          },
          optionalBodySupportNames.getValue(service.typeName.packageName),
        ),
      )
    }
    if (options.resourceAdapters) {
      val adapter =
        KotlinJAXRSResourceAdapterGenerator(
          jaxRsTypes,
          options.quarkus,
          securityGenerator,
          quarkusSecurityGenerator,
        )
      val endpointAuthentication =
        service.service.operations.associate { operation ->
          operation.id.kotlinIdentifierName to api.endpointAuthentication(service.service, operation)
        }
      typeRegistry.addServiceType(service.typeName, adapter.handler(serviceType.build()))
      typeRegistry.addServiceType(
        adapter.resourceTypeName(service.typeName),
        adapter.resource(
          service.typeName,
          serviceType.build(),
          endpointAuthentication,
          service.subresourcePath == null,
          if (options.enforceSecuritySchemes) {
            service.service.operations.associate { operation ->
              operation.id.kotlinIdentifierName to
                api.endpointSecurityPolicy(service.service, operation, options.generationContext(Server))
            }
          } else {
            emptyMap()
          },
        ),
      )
    } else {
      typeRegistry.addServiceType(service.typeName, serviceType)
    }
  }

  private val nativePayloads by lazy {
    KotlinNativePayloads(
      api.source,
      modelProperties,
      beanValidationTypes,
      { it.modelOrNull(apiIndex) },
      { it.kotlinTypeName().withUseSiteValidationAnnotations(it) },
      { it.modelValidationAnnotations(AnnotationSpec.UseSiteTarget.FIELD) },
      typeRegistry::addModelType,
    )
  }

  private fun GeneratedModel.nativeValidationName(): ClassName {
    // Dependency-owned value classes cannot contain generated validation helpers.
    val owner =
      if (target(preferredTargetId, "kotlin")?.typeName != null) {
        ClassName(
          target(preferredTargetId, "kotlin")?.modelPackageName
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
    return if (model?.target(preferredTargetId, "kotlin")?.typeName != null &&
      modelProperties.hasUnionCommonRules(model)
    ) {
      model.nativeValidationName()
    } else {
      kotlinTypeName()
    }
  }

  private fun generateModelTypes() {
    val models =
      api.models.filter { model ->
        model.scope == null ||
          (api.services.any { it.name == model.scope.service } && model.kotlinClassName().enclosingClassName() == null)
      }
    if (typeRegistry.options.contains(ValidationConstraints)) {
      models.filter { it.isAliasLike || modelProperties.hasUnionCommonRules(it) }.forEach { model ->
        nativePayloads.register(
          GeneratedTypeRef.named(model.name, scope = model.scope, source = model.source),
          model.nativeValidationName().also { typeRegistry.outputOwnership.bind(it, model.modelOutputOrigin()) },
          shapeType = { it.commonSchemaOwner() },
          commonRules =
            model.target(preferredTargetId, "kotlin")?.typeName != null && modelProperties.hasUnionCommonRules(model),
        )
      }
      api.services
        .flatMap { service ->
          service.operations.flatMap { operation ->
            (listOfNotNull(operation.requestBody?.type, operation.primarySuccessResponse()?.type))
              .filter { it.kind in setOf(GeneratedTypeRef.Kind.ARRAY, GeneratedTypeRef.Kind.MAP) }
              .map { (it to serviceTypeName(service).packageName) to service.outputOrigin(api) }
          }
        }.groupBy({ it.first }, { it.second })
        .entries
        .forEachIndexed { index, (placedReference, origins) ->
          val (reference, placement) = placedReference
          val name =
            ClassName(
              placement,
              "Payload${index + 1}Validation",
            )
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
      beanValidationTypes.takeIf { KotlinTypeRegistry.Option.ValidationConstraints in typeRegistry.options },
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
      addNativeModelGraphs(modelTypes, modelProperties, beanValidationTypes) { it.commonSchemaOwner() }
    }
    if (typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)) {
      modelTypes.forEach { (name, entry) ->
        val (model, builder) = entry
        val constructor = builder.build().primaryConstructor
        if (model.kind == GeneratedModel.Kind.OBJECT && constructor != null) {
          builder.addInitializerBlock(
            KotlinNativeSchema.constructor(name, constructor.parameters, beanValidationTypes),
          )
        }
      }
    }
    if (typeRegistry.problemLibrary == KotlinProblemLibrary.QUARKUS) {
      addQuarkusProblemExtensions(modelTypes, modelProperties, typeRegistry.options)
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
    if (!typeRegistry.options.contains(JacksonAnnotations)) {
      return null
    }
    val fallback = discriminatorFallbacks[this] ?: return null
    val hierarchyTypeName = kotlinClassName()
    val fallbackTypeName = ClassName(hierarchyTypeName.packageName, fallback.modelName.toUpperCamelCase())
    val hierarchyIsClass =
      kind == GeneratedModel.Kind.OBJECT &&
        (typeRegistry.options.contains(ImplementModel) || isProblemModel()) &&
        !isDiscriminatorMappingUnionInterface
    val type =
      fallback.kotlinFallbackTypeSpec(
        fallbackTypeName,
        hierarchyTypeName,
        hierarchyIsClass,
        kind == GeneratedModel.Kind.OBJECT && !isDiscriminatorMappingUnionInterface,
        validation =
          beanValidationTypes.takeIf {
            typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints)
          },
        annotations = { property, target -> property.modelValidationAnnotations(target) },
      ) { property -> property.modelPropertyTypeName() }
    if (typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints) &&
      !(fallback.hierarchy.tolerance ?: fallback.enumModel?.tolerance)
        .allowsUnknown(options.generationContext(generationMode, PayloadUse.Request))
    ) {
      type.addAnnotation(beanValidationTypes.knownVariant())
    }
    return fallbackTypeName to type
  }

  private fun GeneratedApi.jaxRsServices(): List<GeneratedService> =
    services
      .mapNotNull { service ->
        service
          .copy(operations = service.operations.filter { operation -> operation.isJaxRsOperation(service) })
          .takeIf { filtered -> filtered.operations.isNotEmpty() }
      }

  private fun GeneratedOperation.isJaxRsOperation(service: GeneratedService): Boolean =
    method.uppercase() !in asyncApiOperationMethods ||
      (path.startsWith("/") && !hasNonHttpProtocolBinding() && service.allowsHttpSubscriptions())

  private fun GeneratedOperation.hasNonHttpProtocolBinding(): Boolean =
    protocol
      ?.bindings
      .orEmpty()
      .any { binding -> !binding.protocol.isHttpProtocol() }

  private fun String.isHttpProtocol(): Boolean = equals("http", ignoreCase = true) || equals("https", ignoreCase = true)

  private fun generateProblemTypes(services: List<GeneratedService>) {
    val referencedProblems =
      services
        .flatMap { service ->
          service.referencedProblems(apiIndex) +
            service.operations.flatMap { operation ->
              val policy = operation.resolvedPolicy()
              listOf(
                policy?.retry?.value?.retryOn,
                policy?.retry?.value?.abortOn,
                policy?.circuitBreaker?.value?.failOn,
                policy?.circuitBreaker?.value?.skipOn,
              ).filterNotNull()
                .flatten()
                .filter { it.problem != null }
                .map { it.generatedProblem() }
            }
        }.distinctBy { problem -> problem.typeUri }

    (if (api.services.isEmpty()) api.problems else referencedProblems).distinctBy { it.typeUri }.forEach { problem ->
      typeRegistry.outputOwnership.bind(problem.typeName(), problem.outputOrigin(api))
      typeRegistry.addModelType(problem.typeName(), problem.problemType())
    }
  }

  private fun generateZanzibarUserExtractorType(services: List<GeneratedService>) {
    if (!options.quarkus || generationMode != Server) {
      return
    }

    val userSource = api.zanzibarUserSourceOrNull() ?: return
    userSource.jwt?.let { jwtUserSource ->
      val typeName = zanzibarJwtUserExtractorTypeName(services)
      typeRegistry.addServiceType(typeName, jwtUserSource.zanzibarJwtUserExtractorType(typeName))
    }
  }

  private fun GeneratedApi.zanzibarUserSourceOrNull(): GeneratedZanzibarUserSource? {
    val sources =
      (
        listOfNotNull(auth?.zanzibarUserSource) +
          services.flatMap { service ->
            listOfNotNull(service.auth?.zanzibarUserSource) +
              service.operations.mapNotNull { operation -> operation.auth?.zanzibarUserSource }
          }
      ).distinct()

    if (sources.size > 1) {
      genError(
        "Cannot generate more than one Zanzibar user source: " +
          sources.joinToString("; ") { it.diagnosticDescription() },
      )
    }

    return sources.singleOrNull()
  }

  private fun GeneratedZanzibarUserSource.diagnosticDescription(): String =
    listOfNotNull(
      jwt?.let { jwt -> "jwt(${jwt.diagnosticDescription()})" },
    ).takeIf { it.isNotEmpty() }?.joinToString()
      ?: toString()

  private fun GeneratedZanzibarJwtUserSource.diagnosticDescription(): String =
    "claims=${claims.distinct()}, principalFallback=$principalFallback"

  private fun GeneratedZanzibarJwtUserSource.zanzibarJwtUserExtractorType(typeName: ClassName): TypeSpec.Builder {
    val principalParameterName = if (principalFallback) "principal" else "_principal"
    val claimExpressions =
      claims
        .distinct()
        .map { claim ->
          if (claim == "sub") {
            CodeBlock.of("jwt.subject")
          } else {
            CodeBlock.of("jwt.getClaim<String>(%S)", claim)
          }
        }
    val fallbackExpression =
      if (principalFallback) {
        CodeBlock.of("principal?.name?.takeIf·{·it.isNotBlank()·}")
      } else {
        CodeBlock.of("null")
      }
    val userIdExpression =
      CodeBlock
        .builder()
        .apply {
          if (claimExpressions.isEmpty()) {
            add("%L", fallbackExpression)
          } else {
            add("listOfNotNull(\n")
            indent()
            claimExpressions.forEach { claimExpression -> add("%L,\n", claimExpression) }
            unindent()
            add(").firstOrNull·{·it.isNotBlank()·}")
            if (principalFallback) {
              add("·?:·%L", fallbackExpression)
            }
          }
        }.build()

    val extractUser =
      FunSpec
        .builder("extractUser")
        .addModifiers(KModifier.OVERRIDE)
        // Zanzibar passes null for anonymous requests despite its non-null Java parameter annotation.
        .addAnnotation(
          AnnotationSpec.builder(Suppress::class).addMember("%S", "WRONG_NULLABILITY_FOR_JAVA_OVERRIDE").build(),
        ).addParameter(principalParameterName, Principal::class.asTypeName().copy(nullable = true))
        .addParameter("discoveredUserType", STRING.copy(nullable = true))
        .returns(OPTIONAL.parameterizedBy(fgaUser))
        .addCode(
          CodeBlock
            .builder()
            .add("val userId =·%L\n", userIdExpression)
            .add("val userType = discoveredUserType ?: return %T.empty()\n", OPTIONAL)
            .add("return userId?.let·{·%T.of(%T(userType,·it))·}·?:·%T.empty()\n", OPTIONAL, fgaUser, OPTIONAL)
            .build(),
        ).build()

    return TypeSpec
      .classBuilder(typeName)
      .addAnnotation(applicationScopedAnnotation)
      .primaryConstructor(
        FunSpec
          .constructorBuilder()
          .addParameter("jwt", jsonWebToken)
          .build(),
      ).addProperty(
        PropertySpec
          .builder("jwt", jsonWebToken, KModifier.PRIVATE)
          .initializer("jwt")
          .build(),
      ).addSuperinterface(userExtractor)
      .addFunction(extractUser)
  }

  private fun zanzibarJwtUserExtractorTypeName(services: List<GeneratedService>): ClassName {
    // This CDI bean is invocation-wide: duplicating it per package would make injection ambiguous.
    val servicePackageName =
      api.target(preferredTargetId, "kotlin")?.packageName
        ?: services.map { serviceTypeName(it).packageName }.distinct().singleOrNull()
        ?: genError(
          "Zanzibar user extraction spans multiple service packages; specify a document or invocation service package",
        )
    return ClassName.bestGuess("$servicePackageName.ZanzibarJwtUserExtractor")
  }

  private fun GeneratedService.serviceType(
    serviceTypeName: ClassName,
    subresourcePath: String? = null,
  ): TypeSpec.Builder {
    val typeBuilder = TypeSpec.interfaceBuilder(serviceTypeName)

    if (subresourcePath == null) {
      servicePath()
        ?.takeIf { path -> path.isNotEmpty() }
        ?.let { path -> typeBuilder.addAnnotation(jaxRsTypes.path, path) }
      typeBuilder.addQuarkusRestClientAnnotations(
        expandedBaseUri().takeUnless { name in nativeClientServices },
        api.jaxrs?.restClient.mergeWith(jaxrs?.restClient),
        hasClientSecurityBindings(),
      )
    }

    if (defaultMediaTypes.isNotEmpty()) {
      if (!hasRawSseResponses) {
        typeBuilder.addAnnotation(jaxRsTypes.produces, defaultMediaTypes)
      }
      typeBuilder.addAnnotation(
        jaxRsTypes.consumes,
        if (generationMode == Client) defaultMediaTypes.take(1) else defaultMediaTypes,
      )
    }

    problemRegistrationType()?.let(typeBuilder::addType)

    val operationNames = NameAllocator().apply { operations.forEach { newName(it.id.kotlinIdentifierName) } }
    operations.forEach { operation ->
      val renderedOperation =
        if (options.resourceAdapters && subresourcePath != null) {
          operation.copy(path = operation.path.relativeToSubresourcePath(subresourcePath))
        } else {
          operation.withoutSubresourcePath(subresourcePath)
        }
      val operationParameters = renderedOperation.operationParameters()
      renderedOperation.nullifyFunction(operationParameters)?.let(typeBuilder::addFunction)
      KotlinQuarkusClientOperations.add(
        renderedOperation.operationFunction(this, operationParameters),
        typeBuilder,
        operationNames,
      )
    }

    apiIndex
      .referencedScopedModels(this)
      .filter { it.kotlinClassName().enclosingClassName() != null }
      .mapNotNull { model -> model.modelType() }
      .map { modelType -> modelType.build() }
      .forEach(typeBuilder::addType)

    policyGuards[serviceTypeName]?.let { guards ->
      if (typeBuilder.typeSpecs.any { it.name == "Guards" }) {
        genError("Service '${serviceTypeName.canonicalName}' reserves nested name 'Guards' for status policies")
      }
      typeBuilder.addType(guards.generate())
      typeRegistry.requireBeanArchive(serviceTypeName)
    }

    return typeBuilder.withNativeClientDefaults()
  }

  private fun aggregateServiceTypeName(): ClassName {
    val servicePackageName =
      api.target(preferredTargetId, "kotlin")?.packageName

        ?: genError("No service package specified, one must be specified via options or in source IR")
    val serviceName = (options.aggregateServiceName ?: options.serviceSuffix).ifBlank { "API" }
    return ClassName.bestGuess("$servicePackageName.$serviceName")
  }

  private fun generateAggregateServiceType(
    aggregateTypeName: ClassName,
    services: List<GeneratedJaxRsService>,
  ): TypeSpec.Builder {
    val names = NameAllocator()
    val typeBuilder =
      TypeSpec
        .interfaceBuilder(aggregateTypeName)
        .addModifiers(KModifier.PUBLIC)

    typeBuilder.addAnnotation(jaxRsTypes.path, aggregateServicePath(services))
    typeBuilder.addQuarkusRestClientAnnotations(
      services
        .firstNotNullOfOrNull { service ->
          service.service.expandedBaseUri()
        }.takeUnless { nativeClientServices.isNotEmpty() },
      api.jaxrs?.restClient,
      services.any { it.service.hasClientSecurityBindings() },
    )

    if (defaultMediaTypes.isNotEmpty()) {
      if (!hasRawSseResponses) {
        typeBuilder.addAnnotation(jaxRsTypes.produces, defaultMediaTypes)
      }
      typeBuilder.addAnnotation(
        jaxRsTypes.consumes,
        if (generationMode == Client) defaultMediaTypes.take(1) else defaultMediaTypes,
      )
    }

    services
      .forEach { service ->
        val methodName = names.newName(service.service.aggregateMethodName(), service)
        typeBuilder.addFunction(service.subresourceLocator(methodName))
      }

    return typeBuilder.withNativeClientDefaults()
  }

  private fun TypeSpec.Builder.withNativeClientDefaults(): TypeSpec.Builder =
    apply {
      if (generationMode == Client &&
        options.quarkus &&
        funSpecs.any { function -> function.parameters.any { it.defaultValue != null } }
      ) {
        // Quarkus rejects Kotlin DefaultImpls compatibility classes, including default-argument bridges.
        val defaults = ClassName("kotlin.jvm", "JvmDefaultWithoutCompatibility")
        if (annotations.none { it.typeName == defaults }) addAnnotation(defaults)
      }
    }

  private fun aggregateServicePath(services: List<GeneratedJaxRsService>): String =
    services
      .mapNotNull { service -> service.service.servicePath() }
      .distinct()
      .singleOrNull()
      ?.takeIf { path -> path.isNotEmpty() }
      ?: "/"

  private fun GeneratedJaxRsService.subresourceLocator(methodName: String): FunSpec {
    val path =
      subresourcePath
        ?: genError("Cannot generate aggregate locator for service '${service.name}' without path")
    val names = NameAllocator()
    val functionBuilder =
      FunSpec
        .builder(methodName)
        .addModifiers(KModifier.ABSTRACT)
        .returns(typeName)

    if (path.isNotEmpty()) {
      functionBuilder.addAnnotation(jaxRsTypes.path, path)
    }

    service.subresourcePathParameters(path).forEach { parameter ->
      val proposedName = parameter.name.kotlinIdentifierName
      functionBuilder.addParameter(
        parameter.parameterSpec(
          names.newName(proposedName, parameter),
          GeneratedParameter.Location.PATH,
        ),
      )
    }

    return functionBuilder.build()
  }

  private fun GeneratedService.aggregateMethodName(): String =
    typeSimpleName()
      .removeSuffix(options.serviceSuffix)
      .ifBlank { name.removeSuffix("Service") }
      .toLowerCamelCase()
      .kotlinIdentifierName

  private fun GeneratedService.subresourcePath(): String? {
    val operationSegments = operations.map { operation -> operation.path.pathSegments() }.filter { it.isNotEmpty() }
    if (operationSegments.isEmpty()) {
      return null
    }

    val firstSegments = operationSegments.first()
    val commonSegments =
      firstSegments
        .indices
        .takeWhile { index -> operationSegments.all { segments -> segments.getOrNull(index) == firstSegments[index] } }
        .map { index -> firstSegments[index] }

    if (commonSegments.isEmpty()) {
      return null
    }

    return "/" + commonSegments.joinToString("/")
  }

  private fun GeneratedService.subresourcePathParameters(path: String): List<GeneratedParameter> {
    val parameterNames = path.pathParameterNames()
    if (parameterNames.isEmpty()) {
      return emptyList()
    }

    val pathParameters =
      operations
        .flatMap { operation -> operation.parameters }
        .filter { parameter -> parameter.location == GeneratedParameter.Location.PATH }
        .distinctBy { parameter -> parameter.serializationName ?: parameter.name }
        .associateBy { parameter -> parameter.serializationName ?: parameter.name }

    return parameterNames.map { name ->
      pathParameters[name]
        ?: genError("No path parameter '$name' found for aggregate service '${this.name}'")
    }
  }

  private fun GeneratedOperation.withoutSubresourcePath(subresourcePath: String?): GeneratedOperation {
    if (subresourcePath == null) {
      return this
    }

    val subresourceParameterNames = subresourcePath.pathParameterNames().toSet()
    val filteredParameters =
      parameters.filterNot { parameter ->
        parameter.location == GeneratedParameter.Location.PATH &&
          (parameter.serializationName ?: parameter.name) in subresourceParameterNames
      }

    return copy(
      path = path.relativeToSubresourcePath(subresourcePath),
      parameters = filteredParameters,
    )
  }

  private fun String.relativeToSubresourcePath(subresourcePath: String): String {
    val pathSegments = pathSegments()
    val subresourceSegments = subresourcePath.pathSegments()
    if (subresourceSegments.isEmpty() || !pathSegments.startsWithSegments(subresourceSegments)) {
      return this
    }

    val relativeSegments = pathSegments.drop(subresourceSegments.size)
    return if (relativeSegments.isEmpty()) "" else "/" + relativeSegments.joinToString("/")
  }

  private fun String.pathSegments(): List<String> =
    trim('/')
      .split("/")
      .filter { segment -> segment.isNotEmpty() }

  private fun String.pathParameterNames(): List<String> =
    pathSegments()
      .mapNotNull { segment ->
        segment
          .takeIf { it.startsWith("{") && it.endsWith("}") }
          ?.removePrefix("{")
          ?.removeSuffix("}")
      }.distinct()

  private fun List<String>.startsWithSegments(prefix: List<String>): Boolean =
    size >= prefix.size && prefix.indices.all { index -> this[index] == prefix[index] }

  private fun GeneratedService.servicePath(): String? {
    if (name in nativeClientServices) return null
    val expandedBaseUri = expandedBaseUri() ?: return null
    val baseUriMode =
      options.baseUriMode ?: if (generationMode == Client && !options.quarkus) {
        KotlinJAXRSOptions.BaseUriMode.FULL
      } else {
        KotlinJAXRSOptions.BaseUriMode.PATH_ONLY
      }

    return when (baseUriMode) {
      KotlinJAXRSOptions.BaseUriMode.FULL -> expandedBaseUri
      KotlinJAXRSOptions.BaseUriMode.PATH_ONLY ->
        try {
          URI(expandedBaseUri).path
        } catch (_: Throwable) {
          expandedBaseUri.replace("//", "").dropWhile { it != '/' }
        }
    }
  }

  private fun GeneratedService.problemRegistrationType(): TypeSpec? {
    val referencedProblems = referencedProblems(apiIndex)
    val schemaProblems = referencedSchemaProblems(apiIndex)
    if (!typeRegistry.options.contains(JacksonAnnotations) ||
      referencedProblems.isEmpty() &&
      schemaProblems.isEmpty()
    ) {
      return null
    }

    return TypeSpec
      .companionObjectBuilder()
      .addFunction(
        FunSpec
          .builder("registerProblems")
          .addParameter("mapper", OBJECT_MAPPER)
          .apply {
            if (referencedProblems.isNotEmpty()) {
              addCode(
                "mapper.registerSubtypes(⇥\n" +
                  referencedProblems.joinToString(",\n") { "%T::class.java" } +
                  "⇤\n)",
                *referencedProblems.map { problem -> problem.typeName() }.toTypedArray(),
              )
            }
            if (schemaProblems.isNotEmpty()) {
              if (referencedProblems.isNotEmpty()) addCode("\n")
              addCode(
                "mapper.registerSubtypes(⇥\n" +
                  schemaProblems.entries.joinToString(",\n") { "%T(%T::class.java, %S)" } +
                  "⇤\n)",
                *schemaProblems
                  .flatMap { (uri, model) ->
                    listOf(JACKSON_NAMED_TYPE, model.kotlinClassName(), uri)
                  }.toTypedArray(),
              )
            }
          }.build(),
      ).build()
  }

  private fun GeneratedOperation.operationParameters(): List<GeneratedOperationParameter> {
    val names = NameAllocator()
    return operationParameterViews(
      generationMode = generationMode,
      identifierName = { parameter -> parameter.name.kotlinIdentifierName },
      allocateName = { parameter, proposedName -> names.newName(proposedName, parameter) },
    )
  }

  private fun GeneratedOperation.operationFunction(
    service: GeneratedService,
    operationParameters: List<GeneratedOperationParameter>,
  ): FunSpec {
    val functionBuilder =
      FunSpec
        .builder(id.kotlinIdentifierName)
        .addModifiers(KModifier.ABSTRACT)

    val httpMethodAnnClass =
      jaxRsTypes.httpMethod(jaxrsHttpMethod())
        ?: genError("Unsupported HTTP method '$method'")
    functionBuilder.addAnnotation(httpMethodAnnClass)
    if (path.isNotEmpty()) {
      functionBuilder.addAnnotation(jaxRsTypes.path, path)
    }
    if (generationMode == Client) {
      selectedClientSecurity(service, this)?.let { security ->
        if (!options.quarkus) {
          genError(
            "Scoped JAX-RS client security requires Quarkus; use a Sunday client for portable token acquisition",
          )
        }
        val packageName = serviceTypeName(service).packageName
        clientSecurityGenerators
          .getOrPut(packageName) { KotlinQuarkusClientSecurity(packageName, api.name, options.profile) }
          .annotation(security, clientContext(service).profile)
          ?.let(functionBuilder::addAnnotation)
      }
    }
    addQuarkusFaultToleranceAnnotations(service, functionBuilder)
    addQuarkusZanzibarAnnotations(service, functionBuilder)

    val names = NameAllocator()

    if (options.explicitSecurityParameters) {
      api
        .effectiveAuth(service, this)
        ?.securitySchemes
        .orEmpty()
        .forEach { scheme ->
          scheme.explicitSecurityParameters(names).forEach(functionBuilder::addParameter)
        }
    }

    operationParameters
      .withLocation(GeneratedParameter.Location.PATH)
      .forEach { parameter ->
        functionBuilder.addParameter(parameter.source.parameterSpec(parameter.name, GeneratedParameter.Location.PATH))
      }

    operationParameters
      .withLocation(GeneratedParameter.Location.QUERY)
      .forEach { parameter ->
        functionBuilder.addParameter(parameter.source.parameterSpec(parameter.name, GeneratedParameter.Location.QUERY))
      }

    operationParameters
      .withLocation(GeneratedParameter.Location.COOKIE)
      .map { parameter -> parameter.source.parameterSpec(parameter.name, GeneratedParameter.Location.COOKIE) }
      .forEach(functionBuilder::addParameter)

    operationParameters
      .withLocation(GeneratedParameter.Location.HEADER)
      .forEach { parameter ->
        parameter.source.headerParameterSpecOrNull(parameter.name, functionBuilder)?.let(functionBuilder::addParameter)
      }

    requestBody?.let { requestBody ->
      if (requestBody.mediaTypes.isOverridingDefaultMediaTypes() && !operationParameters.hasClientContentTypeHeader()) {
        functionBuilder.addAnnotation(jaxRsTypes.consumes, requestBody.mediaTypes)
      }
      val bodyParameter =
        requestBody
          .bodyParameterSpec(
            jaxrs?.jsonBodyEnabled(generationMode) == true,
            serviceTypeName(service).packageName,
          ).toBuilder()
      if (requestBody.rejectsSuppliedNull()) {
        bodyParameter.addAnnotation(KotlinJAXRSOptionalBodyReader.binding(serviceTypeName(service)))
      }
      functionBuilder.addParameter(bodyParameter.build())
    }

    val response = primarySuccessResponse()
    val responseTypeName = operationReturnTypeName(response, functionBuilder)
    // Raw routes must not inherit a class-level media type that selects Quarkus's SSE/JSON writer.
    if (hasRawSseResponses &&
      sseServerResponseMode() != GeneratedSseServerResponseMode.RAW &&
      functionBuilder.annotations.none { it.typeName == jaxRsTypes.produces }
    ) {
      val produces = response?.mediaTypes.orEmpty().ifEmpty { defaultMediaTypes }
      if (produces.isNotEmpty()) functionBuilder.addAnnotation(jaxRsTypes.produces, produces)
    }
    if (typeRegistry.options.contains(ValidationConstraints) &&
      streaming == null &&
      jaxrs?.sseEnabled(generationMode) != true
    ) {
      response
        ?.takeUnless { it.isNoContent }
        ?.type
        ?.takeUnless {
          val declaration = modelProperties.declarationType(it)
          declaration.name == "file" || declaration.format == "binary"
        }?.let { type ->
          functionBuilder.addAnnotation(
            AnnotationSpec
              .builder(beanValidationTypes.entitySchema)
              .apply {
                nativePayloads.name(type, serviceTypeName(service).packageName)?.let { addMember("%T::class", it) }
              }.build(),
          )
        }
    }
    if (resolvedPolicy()?.hasStatusPredicates == true) {
      val raw = (responseTypeName as? ParameterizedTypeName)?.rawType ?: responseTypeName
      if (jaxrs?.sseEnabled(generationMode) == true ||
        raw.toString() in
        setOf("io.smallrye.mutiny.Multi", "kotlinx.coroutines.flow.Flow", "java.util.concurrent.Future")
      ) {
        genError("Operation '$id' HTTP status policies do not support streaming or Future responses")
      }
    }
    if (responseTypeName != UNIT) {
      functionBuilder.returns(responseTypeName)
    }

    if (generationMode == Server && jaxrs?.isAsynchronous == true) {
      functionBuilder.addParameter(
        ParameterSpec
          .builder("asyncResponse", jaxRsTypes.asyncResponse)
          .addAnnotation(jaxRsTypes.suspended)
          .build(),
      )
    }

    if (generationMode == Server && needsSseContextParameters()) {
      functionBuilder.addParameter(
        ParameterSpec
          .builder("sse", jaxRsTypes.sse)
          .addAnnotation(jaxRsTypes.context)
          .build(),
      )
      functionBuilder.addParameter(
        ParameterSpec
          .builder("sseEvents", jaxRsTypes.sseEventSink)
          .addAnnotation(jaxRsTypes.context)
          .build(),
      )
    }

    if (generationMode == Server && response?.status == 201) {
      functionBuilder.addParameter(
        ParameterSpec
          .builder("uriInfo", jaxRsTypes.uriInfo)
          .addAnnotation(jaxRsTypes.context)
          .build(),
      )
    }

    addContextParameters(functionBuilder)

    return functionBuilder.build()
  }

  private fun GeneratedOperation.jaxrsHttpMethod(): String =
    when {
      method.equals("SUBSCRIBE", ignoreCase = true) &&
        streaming?.kind == GeneratedStreaming.Kind.EVENT_STREAM -> "GET"
      method.equals("PUBLISH", ignoreCase = true) -> "POST"
      else -> method
    }

  private fun GeneratedOperation.addContextParameters(functionBuilder: FunSpec.Builder) {
    val contextParameters = jaxrs?.contextParameters.orEmpty()
    if (contextParameters.isEmpty()) {
      return
    }

    val existingParameterTypes = functionBuilder.parameters.map { parameter -> parameter.type }
    val existingParameterNames = functionBuilder.parameters.map { parameter -> parameter.name }.toMutableSet()

    contextParameters.forEach { contextParameter ->
      val contextType =
        jaxRsTypes.contextType(contextParameter)
          ?: genError("Unsupported JAX-RS context type '$contextParameter'")

      if (!existingParameterTypes.contains(contextType)) {
        val contextParameterName = uniqueContextParameterName(contextParameter, existingParameterNames)
        functionBuilder.addParameter(
          ParameterSpec
            .builder(contextParameterName, contextType)
            .addAnnotation(jaxRsTypes.context)
            .build(),
        )
      }
    }
  }

  private fun GeneratedOperation.addQuarkusFaultToleranceAnnotations(
    service: GeneratedService,
    functionBuilder: FunSpec.Builder,
  ) {
    val effectivePolicy = resolvedPolicy()?.takeIf { it.hasEnabledPolicies } ?: return
    if (!options.quarkus) genError("Operation '$id' uses fault-tolerance policies; enable Quarkus generation")
    val exceptionType: (GeneratedExceptionRef) -> ClassName = { reference ->
      reference.className?.let(ClassName::bestGuess) ?: reference.generatedProblem().typeName()
    }
    if (effectivePolicy.hasStatusPredicates) {
      if (generationMode != Client) genError("Operation '$id' HTTP status policies require Quarkus client generation")
      val abortTypes = KotlinQuarkusClientOperations.requiredAbortTypes(functionBuilder)
      if (abortTypes.isNotEmpty()) {
        genError(
          "Operation '$id' HTTP status policies do not yet support scoped client authentication; choose a profile without status selectors",
        )
      }
      val serviceName = serviceTypeName(service)
      val identifier =
        policyGuards
          .getOrPut(serviceName) {
            KotlinPolicyGuards(typeRegistry.problemLibrarySupport, exceptionType)
          }.add(serviceName.nestedClass("Guards"), id.kotlinIdentifierName, effectivePolicy)
      functionBuilder.addAnnotation(
        AnnotationSpec.builder(KotlinPolicyGuards.applyGuard).addMember("%S", identifier).build(),
      )
      return
    }
    KotlinPolicyAnnotations(exceptionType)
      .annotations(
        effectivePolicy,
        KotlinQuarkusClientOperations.requiredAbortTypes(functionBuilder),
      ).forEach(functionBuilder::addAnnotation)
  }

  private fun GeneratedOperation.resolvedPolicy(): GeneratedPolicyValues? =
    policy?.resolve(options.generationContext(generationMode)) { base, override -> base.merge(override) }

  private fun GeneratedExceptionRef.generatedProblem(): GeneratedProblem {
    val resolved =
      api.problems.singleOrNull { it.name == problem || it.sourceName == problem }
        ?: genError("Policy exception references missing or ambiguous generated problem '$problem'")
    if (resolved.strategy == GeneratedProblem.Strategy.PAYLOAD) {
      genError("Policy exception '$problem' must use an error-subtype problem strategy")
    }
    return resolved
  }

  private fun GeneratedOperation.addQuarkusZanzibarAnnotations(
    service: GeneratedService,
    functionBuilder: FunSpec.Builder,
  ) {
    if (!options.quarkus || generationMode != Server) {
      return
    }

    val zanzibar = api.effectiveAuth(service, this)?.zanzibar.orEmpty()
    if (zanzibar.isEmpty()) {
      return
    }

    if (zanzibar.booleanValue("ignore", "ignored")) {
      functionBuilder.addAnnotation(fgaIgnoreAnnotation)
      return
    }

    zanzibar.objectAnnotation()?.let(functionBuilder::addAnnotation)
    zanzibar.relationAnnotation()?.let(functionBuilder::addAnnotation)
    zanzibar["userType"]?.let { userType ->
      functionBuilder.addAnnotation(
        AnnotationSpec
          .builder(fgaUserTypeAnnotation)
          .addMember("%S", userType)
          .build(),
      )
    }
  }

  private fun Map<String, String>.objectAnnotation(): AnnotationSpec? {
    val type = value("objectType", "resourceType") ?: return null
    return value("objectId", "resourceId")
      ?.let { id ->
        AnnotationSpec
          .builder(fgaObjectAnnotation)
          .addMember("id = %S", id)
          .addMember("type = %S", type)
          .build()
      }
      ?: value("pathParam", "pathParameter", "objectIdPathParam", "resourceIdPathParam", "param")
        ?.let { parameter ->
          AnnotationSpec
            .builder(fgaPathObjectAnnotation)
            .addMember("param = %S", parameter)
            .addMember("type = %S", type)
            .build()
        }
      ?: value("queryParam", "queryParameter", "objectIdQueryParam", "resourceIdQueryParam")
        ?.let { parameter ->
          AnnotationSpec
            .builder(fgaQueryObjectAnnotation)
            .addMember("param = %S", parameter)
            .addMember("type = %S", type)
            .build()
        }
      ?: value("header", "headerName", "objectIdHeader", "resourceIdHeader")
        ?.let { header ->
          AnnotationSpec
            .builder(fgaHeaderObjectAnnotation)
            .addMember("name = %S", header)
            .addMember("type = %S", type)
            .build()
        }
      ?: value("requestProperty", "property", "objectIdRequestProperty", "resourceIdRequestProperty")
        ?.let { property ->
          AnnotationSpec
            .builder(fgaRequestObjectAnnotation)
            .addMember("property = %S", property)
            .addMember("type = %S", type)
            .build()
        }
      ?: genError(
        "Zanzibar object type '$type' requires one of objectId, pathParam, queryParam, header, or requestProperty",
      )
  }

  private fun Map<String, String>.relationAnnotation(): AnnotationSpec? {
    val relation = value("relation", "permission") ?: return null
    val relationMember =
      if (relation.equals("any", ignoreCase = true) || relation == "*") {
        CodeBlock.of("%T.ANY", fgaRelationAnnotation)
      } else {
        CodeBlock.of("%S", relation)
      }
    return AnnotationSpec
      .builder(fgaRelationAnnotation)
      .addMember("%L", relationMember)
      .build()
  }

  private fun Map<String, String>.value(vararg names: String): String? =
    names.firstNotNullOfOrNull { name -> this[name]?.takeIf { it.isNotBlank() } }

  private fun Map<String, String>.booleanValue(vararg names: String): Boolean =
    value(*names)?.toBooleanStrictOrNull() == true

  private fun GeneratedService.expandedBaseUri(): String? {
    val baseUri = baseUri ?: return null
    val parameterValues =
      baseUriParameters.associate { parameter ->
        val wireName = parameter.serializationName ?: parameter.name
        val defaultValue = parameter.defaultValue?.toString() ?: "{$wireName}"
        wireName to defaultValue
      }
    return UriTemplate.buildFromTemplate(baseUri).build().expand(parameterValues)
  }

  private fun TypeSpec.Builder.addQuarkusRestClientAnnotations(
    baseUri: String?,
    restClient: GeneratedJaxrsRestClient?,
    hasSecurityBindings: Boolean = false,
  ) {
    if (generationMode != Client || !options.quarkus) {
      return
    }

    val annotation = jaxRsTypes.registerRestClient ?: return
    addAnnotation(
      AnnotationSpec
        .builder(annotation)
        .apply {
          restClient?.configKey?.let { value -> addMember("configKey = %S", value) }
          baseUri?.let { value -> addMember("baseUri = %S", value) }
        }.build(),
    )
    if (hasSecurityBindings && restClient?.oidcClient != null) {
      genError(
        "Scoped client security cannot be combined with rest-client.oidc-client; select the named application provider in x-sunday-security",
      )
    }
    restClient?.oidcClient?.let { clientName ->
      jaxRsTypes.oidcClientFilter?.let { oidcClientFilter ->
        addAnnotation(
          AnnotationSpec
            .builder(oidcClientFilter)
            .addMember("%S", clientName)
            .build(),
        )
      }
    }
    buildList {
      if (typeRegistry.options.contains(
          ValidationConstraints,
        )
      ) {
        add(beanValidationTypes.clientModelValidation)
      }
      addAll(restClient?.providers.orEmpty().map { it.providerClassName() })
    }.distinct().forEach { provider ->
      jaxRsTypes.registerProvider?.let { registerProvider ->
        addAnnotation(
          AnnotationSpec
            .builder(registerProvider)
            .addMember("%T::class", provider)
            .build(),
        )
      }
    }
  }

  private fun String.providerClassName(): ClassName =
    try {
      ClassName.bestGuess(this)
    } catch (error: IllegalArgumentException) {
      genError("Invalid provider class name '$this' in REST client metadata: ${error.message}")
    }

  private fun uniqueContextParameterName(
    contextParameter: String,
    existingParameterNames: MutableSet<String>,
  ): String {
    var name = contextParameter
    var index = 1
    while (!existingParameterNames.add(name)) {
      name = "$contextParameter$index"
      index += 1
    }
    return name
  }

  private fun GeneratedPayload.rejectsSuppliedNull(): Boolean =
    generationMode == Server &&
      !required &&
      !isQuarkusStreamingRequestBody &&
      !modelProperties.acceptsNull(type) &&
      payloads.none { modelProperties.acceptsNull(it.type) }

  private fun GeneratedPayload.bodyParameterSpec(
    jsonBodyEnabled: Boolean,
    validationPackage: String,
  ): ParameterSpec {
    val typeName = bodyTypeName(jsonBodyEnabled, includeValidationAnnotations = generationMode == Server)
    val builder = ParameterSpec.builder("body", typeName)
    if (!required && generationMode == Client) {
      builder.defaultValue("null")
    }
    if (typeRegistry.options.contains(ValidationConstraints) &&
      typeName.copy(nullable = false) != JSON_NODE &&
      !isQuarkusStreamingRequestBody
    ) {
      if (generationMode == Server) {
        KotlinNativeSchema
          .annotation(
            nativePayloads.property(type).copy(required = required),
            modelProperties,
            beanValidationTypes,
            objectSchema = KotlinNativeSchema.commonSchema(type, modelProperties) { it.commonSchemaOwner() },
          )?.let(builder::addAnnotation)
      } else {
        nativePayloads.name(type, validationPackage)?.let { schema ->
          builder.addAnnotation(
            AnnotationSpec.builder(beanValidationTypes.entitySchema).addMember("%T::class", schema).build(),
          )
        }
      }
    }

    if (generationMode == Server && typeName.copy(nullable = false) != JSON_NODE && !isQuarkusStreamingRequestBody) {
      builder.addValidationAnnotations(
        GeneratedParameter(
          name = "body",
          location = GeneratedParameter.Location.BODY,
          type = type,
        ),
        typeName,
      )
    }

    return builder.build()
  }

  private fun GeneratedPayload.bodyTypeName(
    jsonBodyEnabled: Boolean,
    includeValidationAnnotations: Boolean,
  ): TypeName =
    when {
      // Streaming request bodies are raw transport streams; they intentionally bypass JSON body overrides.
      isQuarkusStreamingRequestBody -> MULTI.parameterizedBy(VERTX_MUTINY_BUFFER)
      jsonBodyEnabled -> JSON_NODE
      includeValidationAnnotations -> type.kotlinTypeName().withUseSiteValidationAnnotations(type, request = true)
      else -> type.kotlinTypeName()
    }.let { if (required) it else it.copy(nullable = true) }

  private val GeneratedPayload.isQuarkusStreamingRequestBody: Boolean
    get() = options.quarkus && streaming?.enabledFor(generationMode) == true

  private fun GeneratedOperation.nullifyFunction(operationParameters: List<GeneratedOperationParameter>): FunSpec? {
    if (generationMode != Client || options.alwaysUseResponseReturn) {
      return null
    }

    val nullify = nullify ?: return null
    val responseTypeName = nullifyReturnTypeName(primarySuccessResponse())
    if (responseTypeName == UNIT) {
      return null
    }

    val functionParameters =
      operationParameters
        .filterNot { parameter -> parameter.isConstant }
        .map { parameter -> parameter.nullifyParameterSpec() } +
        listOfNotNull(
          requestBody?.let { requestBody ->
            val typeName =
              requestBody.bodyTypeName(
                jaxrs?.jsonBodyEnabled(generationMode) == true,
                includeValidationAnnotations = false,
              )
            ParameterSpec
              .builder("body", typeName)
              .apply { if (!requestBody.required) defaultValue("null") }
              .build()
          },
        )
    val problemTypeNames =
      nullify.problems
        .mapNotNull { problem -> problem.problemOrNull(apiIndex) }
        .filter { problem -> problems.any { referenced -> referenced.name == problem.name } }
        .map { problem -> problem.typeName() }
        .toSet()

    val functionBuilder =
      FunSpec
        .builder("${id.kotlinIdentifierName}OrNull")
        .addParameters(functionParameters)
        .returns(responseTypeName.nullableNullifyReturnType())
        .addCode(
          if (supportedReactiveReturnTypes.contains(responseTypeName.rawType.copy(nullable = false))) {
            reactiveNullifyCode(
              id.kotlinIdentifierName,
              functionParameters,
              responseTypeName,
              nullify.statuses.toSet(),
              problemTypeNames,
            )
          } else {
            nullifyCode(id.kotlinIdentifierName, functionParameters, nullify.statuses.toSet(), problemTypeNames)
          },
        )

    if (options.coroutineServiceMethods && streaming?.kind != GeneratedStreaming.Kind.EVENT_STREAM) {
      functionBuilder.addModifiers(KModifier.SUSPEND)
    }

    return functionBuilder.build()
  }

  private fun GeneratedOperationParameter.nullifyParameterSpec(): ParameterSpec =
    ParameterSpec
      .builder(name, type.kotlinTypeName().copy(nullable = isNullable))
      .build()

  private fun nullifyCode(
    functionName: String,
    functionParameters: List<ParameterSpec>,
    statuses: Set<Int>,
    problemTypeNames: Set<TypeName>,
  ): CodeBlock {
    val builder =
      CodeBlock
        .builder()
        .beginControlFlow("return try")
        .addStatement("%L(%L)", functionName, functionParameters.joinToString { parameter -> parameter.name })

    val throwableType = typeRegistry.problemLibrarySupport.throwableType
    val statusAccess = typeRegistry.problemLibrarySupport.statusCodeAccess("x")

    problemTypeNames.forEach { problemTypeName ->
      builder
        .nextControlFlow("catch(_: %T)", problemTypeName)
        .addStatement("null")
    }

    if (statuses.isNotEmpty()) {
      builder.nextControlFlow("catch(x: %T)", throwableType)

      if (statuses.size == 1) {
        builder
          .beginControlFlow("if ($statusAccess == %L)", statuses.first())
          .addStatement("null")
          .nextControlFlow("else")
          .addStatement("throw x")
          .endControlFlow()
      } else {
        builder
          .add("when ($statusAccess) {")
          .indent()
          .add("\n")
          .add("%L -> null\n", statuses.joinToString(", "))
          .add("else -> throw x")
          .unindent()
          .add("\n")
          .add("}")
          .add("\n")
      }
    }

    builder.endControlFlow()

    return builder.build()
  }

  private fun reactiveNullifyCode(
    functionName: String,
    functionParameters: List<ParameterSpec>,
    responseTypeName: TypeName,
    statuses: Set<Int>,
    problemTypeNames: Set<TypeName>,
  ): CodeBlock {
    val builder = CodeBlock.builder()
    val throwableType = typeRegistry.problemLibrarySupport.throwableType
    val statusAccess = typeRegistry.problemLibrarySupport.statusCodeAccess("x")

    builder
      .add("return %L(%L)", functionName, functionParameters.joinToString { parameter -> parameter.name })
      .indent()
      .add("\n")

    val nullLiteral =
      when (responseTypeName.rawType.copy(nullable = false)) {
        CompletionStage::class.asTypeName() -> {
          builder.add(".exceptionally { x ->").indent().add("\n")
          "null"
        }

        UNI -> {
          builder.add(".onFailure().recoverWithItem { x ->").indent().add("\n")
          "null"
        }

        RXSINGLE3, RXOBSERVABLE3, RXSINGLE2, RXOBSERVABLE2 -> {
          builder
            .add(".map { %T.of(it) }", Optional::class.asTypeName())
            .add("\n.onErrorReturn { x ->")
            .indent()
            .add("\n")

          "Optional.empty()"
        }

        else -> genError("Unsupported reactive return type for nullify")
      }

    builder.add("when {").indent().add("\n")

    problemTypeNames.forEach { problemTypeName ->
      builder.addStatement("x is %T -> %L", problemTypeName, nullLiteral)
    }

    if (statuses.isNotEmpty()) {
      builder.addStatement(
        "x is %T && ${if (statuses.size == 1) "%L" else "(%L)"} -> %L",
        throwableType,
        statuses.joinToString(" || ") { status -> "$statusAccess == $status" },
        nullLiteral,
      )
    }

    builder
      .add("else -> throw x")
      .unindent()
      .add("\n")
      .add("}")
      .unindent()
      .add("\n")
      .add("}")
      .unindent()
      .add("\n")

    return builder.build()
  }

  private fun GeneratedOperation.nullifyReturnTypeName(response: GeneratedResponse?): TypeName {
    if (response == null) {
      return UNIT
    }
    val successType = response.takeUnless { it.isNoContent }?.type?.kotlinTypeName() ?: UNIT
    val reactive = jaxrs?.isReactive ?: reactiveDefault
    if (reactive && reactiveResponseType != null) {
      return if (response.hasHeaders) {
        reactiveResponseType.parameterizedBy(jaxRsTypes.responseType(successType))
      } else {
        reactiveResponseType.parameterizedBy(successType)
      }
    }
    return returnTypeName(response)
  }

  private fun TypeName.nullableNullifyReturnType(): TypeName {
    val returnType = copy(nullable = false)
    return when {
      returnType.rawType == OPERATION_RESPONSE ->
        returnType.copy(nullable = true)

      returnType is ParameterizedTypeName && returnType.typeArguments.size == 1 -> {
        val elementType = returnType.typeArguments[0]
        val nullableElementType =
          if (rxReturnTypes.contains(returnType.rawType)) {
            Optional::class.asTypeName().parameterizedBy(elementType)
          } else {
            elementType.copy(nullable = true)
          }

        returnType.rawType.parameterizedBy(nullableElementType)
      }

      else -> returnType.copy(nullable = true)
    }
  }

  private val rxReturnTypes: List<TypeName> =
    listOf(
      RXSINGLE2,
      RXSINGLE3,
      RXOBSERVABLE2,
      RXOBSERVABLE3,
    )

  private val supportedReactiveReturnTypes =
    listOf(
      CompletionStage::class.asTypeName(),
      UNI,
    ) + rxReturnTypes

  private fun List<String>.isOverridingDefaultMediaTypes(): Boolean =
    isNotEmpty() && !equalsInAnyOrder(defaultMediaTypes)

  private fun Iterable<GeneratedOperationParameter>.hasClientContentTypeHeader(): Boolean =
    generationMode == Client &&
      any { parameter ->
        parameter.location == GeneratedParameter.Location.HEADER &&
          parameter.wireName.equals("Content-Type", ignoreCase = true)
      }

  private fun GeneratedSecurityScheme.explicitSecurityParameters(names: NameAllocator): List<ParameterSpec> =
    headers.map { header ->
      val wireName = header.serializationName ?: header.name
      val name =
        names.newName(
          name.kotlinIdentifierName + wireName.kotlinTypeName,
          header,
        )
      header.parameterSpec(name, GeneratedParameter.Location.HEADER, requireName = true)
    } +
      queryParameters.map { queryParameter ->
        val wireName = queryParameter.serializationName ?: queryParameter.name
        val name =
          names.newName(
            name.kotlinIdentifierName + wireName.kotlinTypeName,
            queryParameter,
          )
        queryParameter.parameterSpec(name, GeneratedParameter.Location.QUERY, annotate = false)
      }

  private fun GeneratedParameter.headerParameterSpecOrNull(
    name: String,
    functionBuilder: FunSpec.Builder,
  ): ParameterSpec? {
    val wireName = serializationName ?: this.name
    if (constantValue != null) {
      val clientHeaderParam = jaxRsTypes.clientHeaderParam
      if (generationMode == Client && clientHeaderParam != null) {
        functionBuilder.addAnnotation(
          AnnotationSpec
            .builder(clientHeaderParam)
            .addMember("name = %S", wireName)
            .addMember("value = %S", constantValue.toString())
            .build(),
        )
        return null
      } else if (generationMode == Server && !wireName.equals("Content-Type", ignoreCase = true)) {
        return null
      }
    }

    return parameterSpec(name, GeneratedParameter.Location.HEADER, requireName = true)
  }

  private fun GeneratedParameter.parameterSpec(
    name: String,
    location: GeneratedParameter.Location,
    requireName: Boolean = false,
    annotate: Boolean = true,
  ): ParameterSpec {
    val typeName =
      type
        .kotlinTypeName()
        .copy(nullable = isNullableParameter(generationMode))
    val builder = ParameterSpec.builder(name, typeName)
    if (generationMode == Client && defaultValue != null) {
      val defaultCode =
        type.parameterDefaultCode(defaultValue)
          ?: genError("Unsupported default for client parameter '${this.name}'")
      builder.defaultValue(defaultCode)
    }

    if (annotate) {
      builder.addJaxRsParameterAnnotation(location, serializationName ?: this.name, requireName)
    }

    builder.addValidationAnnotations(this, typeName)

    jaxRsDefaultValue()?.let { defaultValue ->
      builder.addAnnotation(
        AnnotationSpec
          .builder(jaxRsTypes.defaultValue)
          .addMember("value = %S", defaultValue)
          .build(),
      )
    }

    return builder.build()
  }

  private fun GeneratedTypeRef.parameterDefaultCode(value: Any?): CodeBlock? {
    if (value == null) return CodeBlock.of("null").takeIf { nullable }
    val typeName = kotlinTypeName().copy(nullable = false)
    val model = modelProperties.declarationModel(this)
    if (value is List<*> && typeName is ParameterizedTypeName && typeName.rawType in setOf(LIST, SET)) {
      val element = modelProperties.declarationType(this).arguments.firstOrNull() ?: model?.aliases?.singleOrNull()
      val factory = if (typeName.rawType == SET) "Set" else "List"
      if (value.isEmpty()) return CodeBlock.of("empty%L()", factory)
      val elements = value.map { element?.parameterDefaultCode(it) ?: return null }
      return elements.joinToCode(prefix = "${factory.lowercase()}Of(", separator = ", ", suffix = ")")
    }
    return KotlinModelDefaults.code(value.toString(), typeName, model, kotlinEnumEntries)
  }

  private fun GeneratedParameter.jaxRsDefaultValue(): String? {
    val value = defaultValue ?: return null
    if (value is List<*>) {
      // JAX-RS injects an empty collection without @DefaultValue; the annotation represents one element only.
      if (generationMode == Client || value.isEmpty()) return null
      when (val element = value.singleOrNull()) {
        is String, is Number, is Boolean -> return element.toString()
      }
      genError(
        "JAX-RS server parameter '$name' requires an empty or single-scalar collection default; use an application adapter for other collection defaults",
      )
    }
    if (value is Map<*, *>) {
      genError("JAX-RS parameter '$name' has an object default that requires an application parameter converter")
    }
    return value.toString()
  }

  private fun ParameterSpec.Builder.addJaxRsParameterAnnotation(
    location: GeneratedParameter.Location,
    wireName: String,
    requireName: Boolean,
  ): ParameterSpec.Builder {
    val paramType =
      when (location) {
        GeneratedParameter.Location.PATH -> JaxRsTypes.ParamType.PATH
        GeneratedParameter.Location.QUERY -> JaxRsTypes.ParamType.QUERY
        GeneratedParameter.Location.HEADER -> JaxRsTypes.ParamType.HEADER
        GeneratedParameter.Location.COOKIE -> JaxRsTypes.ParamType.COOKIE
        else -> return this
      }

    return addAnnotation(
      AnnotationSpec
        .builder(jaxRsTypes.paramAnnotation(paramType))
        .apply {
          if (requireName || jaxRsTypes.isNameRequiredForParameters) {
            addMember("value = %S", wireName)
          }
        }.build(),
    )
  }

  private fun ParameterSpec.Builder.addValidationAnnotations(
    parameter: GeneratedParameter,
    typeName: TypeName,
  ): ParameterSpec.Builder {
    if (!typeRegistry.options.contains(ValidationConstraints)) {
      return this
    }

    if (parameter.requiresNotNullValidation()) {
      addAnnotation(beanValidationTypes.notNull)
    }

    if (parameter.location != GeneratedParameter.Location.BODY &&
      (
        parameter.type.requiresCascadedValidation() ||
          modelProperties.declarationType(parameter.type).kind in
          setOf(GeneratedTypeRef.Kind.ARRAY, GeneratedTypeRef.Kind.MAP)
      )
    ) {
      addAnnotation(
        AnnotationSpec
          .builder(beanValidationTypes.cascadedValues)
          .addMember("mode = %T::class", beanValidationTypes.requestMode)
          .build(),
      )
    } else if (parameter.type.requiresCascadedValidation() && typeName.copy(nullable = false) != ANY) {
      addAnnotation(beanValidationTypes.valid)
      addAnnotation(beanValidationTypes.requestGroupConversion())
    }

    parameter.validation.validationAnnotations(parameter.type).forEach(::addAnnotation)
    if (generationMode == Server &&
      parameter.location == GeneratedParameter.Location.HEADER &&
      (parameter.serializationName ?: parameter.name).equals("Content-Type", ignoreCase = true) &&
      parameter.constantValue is String &&
      typeName.copy(nullable = false) == STRING
    ) {
      addAnnotation(
        AnnotationSpec
          .builder(beanValidationTypes.pattern)
          .addMember("regexp = %S", Regex.escape(parameter.constantValue))
          .build(),
      )
    }

    return this
  }

  private fun GeneratedParameter.requiresNotNullValidation(): Boolean =
    required &&
      defaultValue == null &&
      !type.nullable &&
      location != GeneratedParameter.Location.PATH

  private fun TypeName.withUseSiteValidationAnnotations(
    type: GeneratedTypeRef,
    request: Boolean = false,
  ): TypeName {
    if (!typeRegistry.options.contains(ValidationConstraints) || this !is ParameterizedTypeName) {
      return this
    }

    val resolved = modelProperties.declarationType(type)
    val model = modelProperties.declarationModel(type)
    val typeRefArguments =
      when {
        resolved.kind == GeneratedTypeRef.Kind.MAP -> listOf(GeneratedTypeRef.scalar("string")) + resolved.arguments
        model?.kind == GeneratedModel.Kind.MAP -> listOf(GeneratedTypeRef.scalar("string")) + model.aliases
        resolved.arguments.isNotEmpty() -> resolved.arguments
        model?.kind == GeneratedModel.Kind.ARRAY -> model.aliases
        else -> emptyList()
      }
    if (typeRefArguments.size != typeArguments.size) {
      return this
    }

    val argumentTypes =
      typeArguments.zip(typeRefArguments).map { (argumentTypeName, argumentType) ->
        val elementSchema =
          KotlinNativeSchema.annotation(
            nativePayloads.property(argumentType),
            modelProperties,
            beanValidationTypes,
            objectSchema = KotlinNativeSchema.commonSchema(argumentType, modelProperties) { it.commonSchemaOwner() },
          )
        val annotatedType =
          argumentTypeName.withUseSiteValidationAnnotations(argumentType, request).let {
            it.copy(annotations = it.annotations + listOfNotNull(elementSchema))
          }
        if (argumentType.requiresCascadedValidation() && argumentTypeName !is ParameterizedTypeName) {
          annotatedType.copy(
            annotations =
              annotatedType.annotations +
                AnnotationSpec
                  .builder(beanValidationTypes.valid)
                  .build() + listOfNotNull(beanValidationTypes.requestGroupConversion().takeIf { request }),
          )
        } else {
          annotatedType
        }
      }

    // Kotlin's parameter wildcards place element constraints on bounds Hibernate cannot traverse.
    return rawType.parameterizedBy(argumentTypes).copy(
      nullable = isNullable,
      annotations = annotations + AnnotationSpec.builder(JvmSuppressWildcards::class).build(),
    )
  }

  private fun GeneratedTypeRef.requiresCascadedValidation(): Boolean {
    val model = modelProperties.declarationModel(this)
    return when {
      model?.kind == GeneratedModel.Kind.ENUM -> model.unknownValue != null
      model?.nominal == true -> true
      model?.kind == GeneratedModel.Kind.OBJECT -> !model.isFreeformObject
      model?.kind == GeneratedModel.Kind.UNION -> model.isObjectUnionSealedInterface
      else -> false
    }
  }

  private fun GeneratedModelProperty.modelValidationAnnotations(
    useSite: AnnotationSpec.UseSiteTarget? = AnnotationSpec.UseSiteTarget.GET,
    patchable: Boolean = false,
  ): List<AnnotationSpec> =
    if (!typeRegistry.options.contains(ValidationConstraints)) {
      emptyList()
    } else {
      buildList {
        KotlinNativeSchema
          .annotation(
            if (patchable) copy(required = true) else this@modelValidationAnnotations,
            modelProperties,
            beanValidationTypes,
            useSite,
            objectSchema = KotlinNativeSchema.commonSchema(type, modelProperties) { it.commonSchemaOwner() },
          )?.let(::add)
        if (type.format.equals("email", ignoreCase = true)) {
          add(AnnotationSpec.builder(beanValidationTypes.email).apply { useSite?.let(::useSiteTarget) }.build())
        }
        if (type.requiresCascadedValidation()) {
          add(AnnotationSpec.builder(beanValidationTypes.valid).apply { useSite?.let(::useSiteTarget) }.build())
        }
      }
    }

  private fun Map<String, String>.validationAnnotations(
    type: GeneratedTypeRef,
    useSiteTarget: AnnotationSpec.UseSiteTarget? = null,
  ): List<AnnotationSpec> =
    if (type.modelOrNull(apiIndex)?.target(preferredTargetId, "kotlin")?.typeName != null) {
      listOfNotNull(
        KotlinNativeSchema.annotation(
          nativePayloads.property(type).copy(required = false, validation = this),
          modelProperties,
          beanValidationTypes,
          useSiteTarget,
        ),
      )
    } else if (modelProperties.declarationModel(type)?.nominal == true) {
      emptyList()
    } else {
      buildList {
        val sizeBuilder = sizeAnnotationBuilder()
        if (sizeBuilder != null) {
          add(sizeBuilder.withUseSiteTarget(useSiteTarget).build())
        }

        if (type.format.equals("email", ignoreCase = true)) {
          add(AnnotationSpec.builder(beanValidationTypes.email).withUseSiteTarget(useSiteTarget).build())
        }

        this@validationAnnotations["pattern"]?.let { pattern ->
          add(
            AnnotationSpec
              .builder(beanValidationTypes.pattern)
              .withUseSiteTarget(useSiteTarget)
              .addMember("regexp = %P", pattern)
              .build(),
          )
        }

        if (type.name in listOf("integer", "int32", "int64", "long")) {
          this@validationAnnotations["maximum"]?.let { maximum ->
            add(
              AnnotationSpec
                .builder(beanValidationTypes.max)
                .withUseSiteTarget(useSiteTarget)
                .addMember("value = %L", maximum)
                .build(),
            )
          }
          this@validationAnnotations["minimum"]?.let { minimum ->
            add(
              AnnotationSpec
                .builder(beanValidationTypes.min)
                .withUseSiteTarget(useSiteTarget)
                .addMember("value = %L", minimum)
                .build(),
            )
          }
        } else if (type.name in listOf("number", "double")) {
          this@validationAnnotations["maximum"]?.let { maximum ->
            add(
              AnnotationSpec
                .builder(beanValidationTypes.decimalMax)
                .withUseSiteTarget(useSiteTarget)
                .addMember("value = %S", maximum)
                .build(),
            )
          }
          this@validationAnnotations["minimum"]?.let { minimum ->
            add(
              AnnotationSpec
                .builder(beanValidationTypes.decimalMin)
                .withUseSiteTarget(useSiteTarget)
                .addMember("value = %S", minimum)
                .build(),
            )
          }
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

  private fun Map<String, String>.sizeAnnotationBuilder(): AnnotationSpec.Builder? {
    var sizeBuilder: AnnotationSpec.Builder? = null
    this["maxLength"]?.let { maxLength ->
      sizeBuilder = AnnotationSpec.builder(beanValidationTypes.size).addMember("max = %L", maxLength)
    }
    this["minLength"]?.let { minLength ->
      sizeBuilder = (sizeBuilder ?: AnnotationSpec.builder(beanValidationTypes.size)).addMember("min = %L", minLength)
    }
    this["maxItems"]?.let { maxItems ->
      sizeBuilder = AnnotationSpec.builder(beanValidationTypes.size).addMember("max = %L", maxItems)
    }
    this["minItems"]?.let { minItems ->
      sizeBuilder = (sizeBuilder ?: AnnotationSpec.builder(beanValidationTypes.size)).addMember("min = %L", minItems)
    }
    return sizeBuilder
  }

  private fun GeneratedOperation.returnTypeName(response: GeneratedResponse?): TypeName {
    if (response == null) {
      return UNIT
    }
    val successType = response.takeUnless { it.isNoContent }?.type?.kotlinTypeName() ?: UNIT
    return if (generationMode == Server || options.alwaysUseResponseReturn || response.hasHeaders) {
      jaxRsTypes.responseType(successType)
    } else {
      successType
    }
  }

  private fun GeneratedOperation.operationReturnTypeName(
    response: GeneratedResponse?,
    functionBuilder: FunSpec.Builder,
  ): TypeName {
    val successType = response?.takeUnless { it.isNoContent }?.type?.kotlinTypeName() ?: UNIT
    val isSse = jaxrs?.sseEnabled(generationMode) == true
    val isEventStream = streaming?.kind == GeneratedStreaming.Kind.EVENT_STREAM
    val isQuarkusEventStream = options.quarkus && isEventStream
    val isStandardJaxRsEventStream = !options.quarkus && isEventStream
    val sseMode = sseServerResponseMode()
    if (generationMode == Server && jaxrs?.sseServerResponseMode != null && !isSse && !isEventStream) {
      genError("SSE response mode requires an SSE operation: $id")
    }
    if (sseMode != GeneratedSseServerResponseMode.TYPED) {
      if (jaxrs?.isAsynchronous == true) genError("SSE response mode cannot be combined with asynchronous: $id")
      if (sseMode == GeneratedSseServerResponseMode.RAW) {
        if (!options.quarkus) genError("Raw SSE responses require Quarkus: $id")
        return ClassName("org.jboss.resteasy.reactive", "RestMulti").parameterizedBy(BYTE_ARRAY)
      }
      functionBuilder.addSseElementTypeAnnotation(response?.mediaTypes.orEmpty())
      return if (options.quarkus) MULTI.parameterizedBy(jaxRsTypes.sseOutboundEvent) else UNIT
    }

    if (
      (isEventStream && options.coroutineFlowMethods && !isQuarkusEventStream && !isStandardJaxRsEventStream) ||
      (!isEventStream && options.coroutineServiceMethods)
    ) {
      functionBuilder.addModifiers(KModifier.SUSPEND)
    }

    val reactive = jaxrs?.isReactive ?: reactiveDefault
    if (reactive && reactiveResponseType != null && !isSse && !isEventStream) {
      return if (generationMode == Server || options.alwaysUseResponseReturn || response.hasHeaders) {
        reactiveResponseType.parameterizedBy(jaxRsTypes.responseType(successType))
      } else {
        reactiveResponseType.parameterizedBy(successType)
      }
    }

    if (jaxrs?.isAsynchronous == true) {
      return UNIT
    }

    if (isSse && !isEventStream) {
      functionBuilder.addSseElementTypeAnnotation(response?.mediaTypes.orEmpty())
      return if (generationMode == Client) {
        jaxRsTypes.sseEventSource
      } else {
        UNIT
      }
    }

    if (isEventStream) {
      functionBuilder.addSseElementTypeAnnotation(response?.mediaTypes.orEmpty())
      if (isStandardJaxRsEventStream) {
        return if (generationMode == Client) {
          jaxRsTypes.sseEventSource
        } else {
          UNIT
        }
      }
      return MULTI.parameterizedBy(eventStreamElementType(response?.type, successType, isSse))
    }

    if (response?.mediaTypes.orEmpty().isOverridingDefaultMediaTypes()) {
      functionBuilder.addAnnotation(jaxRsTypes.produces, response?.mediaTypes.orEmpty())
    }

    return returnTypeName(response)
  }

  private fun FunSpec.Builder.addSseElementTypeAnnotation(mediaTypes: List<String>) {
    val elementTypes = mediaTypes.ifEmpty { defaultMediaTypes }
    if (elementTypes.size > 1) {
      genError("Multiple media types not supported for Server-Sent Events")
    }

    addAnnotation(jaxRsTypes.produces, listOf(SSE_CONTENT_TYPE))
    jaxRsTypes.sseElementType?.let { annotation ->
      elementTypes
        .firstOrNull { mediaType -> mediaType != SSE_CONTENT_TYPE }
        ?.let { elementType -> addAnnotation(annotation, elementType) }
    }
  }

  private fun GeneratedOperation.eventStreamElementType(
    type: GeneratedTypeRef?,
    successType: TypeName,
    isSse: Boolean,
  ): TypeName =
    when (streaming?.eventMode) {
      GeneratedStreaming.EventMode.SIMPLE ->
        when {
          isSse && generationMode == Client -> jaxRsTypes.sseInboundEvent
          isSse && generationMode == Server -> jaxRsTypes.sseOutboundEvent
          else -> successType
        }

      GeneratedStreaming.EventMode.DISCRIMINATED -> type?.eventStreamCommonTypeName() ?: successType
      null -> successType
    }

  private fun GeneratedTypeRef.eventStreamCommonTypeName(): TypeName {
    val eventTypes = flattenedUnionTypes().filter { eventType -> eventType.kind == GeneratedTypeRef.Kind.NAMED }
    val commonBase =
      eventTypes
        .mapNotNull { eventType -> eventType.modelOrNull(apiIndex)?.inherits?.firstOrNull() }
        .takeIf { inheritedTypes -> inheritedTypes.size == eventTypes.size }
        ?.distinctBy { inheritedType -> inheritedType.name to inheritedType.scope }
        ?.singleOrNull()

    return commonBase?.kotlinTypeName() ?: kotlinTypeName()
  }

  private val hasRawSseResponses by lazy {
    api.services.any { service ->
      service.operations.any {
        it.sseServerResponseMode() ==
          GeneratedSseServerResponseMode.RAW
      }
    }
  }

  private fun GeneratedOperation.sseServerResponseMode(): GeneratedSseServerResponseMode =
    if (generationMode == Server &&
      (streaming?.kind == GeneratedStreaming.Kind.EVENT_STREAM || jaxrs?.sseEnabled(Server) == true)
    ) {
      jaxrs?.sseServerResponseMode ?: options.sseServerResponseMode
    } else {
      GeneratedSseServerResponseMode.TYPED
    }

  private fun GeneratedOperation.needsSseContextParameters(): Boolean =
    if (sseServerResponseMode() != GeneratedSseServerResponseMode.TYPED) {
      !options.quarkus
    } else {
      (jaxrs?.sseEnabled(generationMode) == true && !options.coroutineServiceMethods) ||
        (streaming?.kind == GeneratedStreaming.Kind.EVENT_STREAM && !options.quarkus)
    }

  private val GeneratedResponse?.hasHeaders: Boolean
    get() = this?.headers?.isNotEmpty() == true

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

    return "${servicePrefix.kotlinTypeName}${options.serviceSuffix}"
  }

  private fun GeneratedModel.modelType(): TypeSpec.Builder? {
    return typeRegistry.outputOwnership.within(modelOutputOrigin()) {
      if (target(preferredTargetId, "kotlin")?.typeName != null) return null
      return nominalGenerator.generate(this) ?: when (kind) {
        GeneratedModel.Kind.ENUM -> {
          val entries = kotlinEnumEntries.entries(this)
          if (unknownValue != null) {
            tolerantEnumTypeSpec(
              kotlinClassName(),
              entries,
              typeRegistry.options.contains(JacksonAnnotations),
              generationMode == Server,
              fallbackValidation =
                beanValidationTypes.knownVariant().takeIf {
                  typeRegistry.options.contains(ValidationConstraints) &&
                    !tolerance.allowsUnknown(options.generationContext(generationMode, PayloadUse.Request))
                },
            )
          } else {
            TypeSpec
              .enumBuilder(kotlinClassName())
              .addModifiers(KModifier.PUBLIC)
              .primaryConstructor(
                FunSpec
                  .constructorBuilder()
                  .addParameter("wireValue", STRING)
                  .build(),
              ).addProperty(
                PropertySpec
                  .builder("wireValue", STRING, KModifier.PRIVATE)
                  .initializer("wireValue")
                  .build(),
              ).addFunction(
                FunSpec
                  .builder("toString")
                  .addModifiers(KModifier.PUBLIC, KModifier.OVERRIDE)
                  .returns(STRING)
                  .apply {
                    if (typeRegistry.options.contains(JacksonAnnotations)) {
                      addAnnotation(JACKSON_JSON_VALUE)
                    }
                  }.addStatement("return wireValue")
                  .build(),
              ).apply {
                if (typeRegistry.options.contains(JacksonAnnotations) || generationMode == Server) {
                  addType(enumCompanionType())
                }
                entries.forEach { entry ->
                  addEnumConstant(
                    entry.name,
                    TypeSpec
                      .anonymousClassBuilder()
                      .addSuperclassConstructorParameter("%S", entry.value)
                      .build(),
                  )
                }
              }
          }
        }

        GeneratedModel.Kind.OBJECT ->
          objectTypeSpec()

        GeneratedModel.Kind.UNION ->
          objectUnionTypeSpecOrNull()

        else -> null
      }
    }
  }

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

    if (typeRegistry.options.contains(ImplementModel) || isProblemModel()) {
      if (!patchable && !isProblemModel() && flattensInheritedProperties && !hasDiscriminatorFallbackSubclass) {
        return dataClassTypeSpec(effectiveInheritedProperties + localProperties)
      }
      return classTypeSpec(classInheritedProperties, classLocalProperties)
    }

    return TypeSpec
      .interfaceBuilder(kotlinClassName())
      .addModifiers(KModifier.PUBLIC)
      .apply {
        addJacksonPolymorphism(this@objectTypeSpec)
        if (patchable) addPatchModelSupport()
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
          addProperty(property.propertySpec(patchable))
        }
      }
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
              .addAnnotations(property.modelValidationAnnotations())
              .initializer(property.name.kotlinIdentifierName)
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

  private fun GeneratedModel.classTypeSpec(
    inheritedProperties: List<GeneratedModelProperty>,
    localProperties: List<GeneratedModelProperty>,
  ): TypeSpec.Builder {
    val isProblemRoot = isProblemRootModel()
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
                declaresProperty =
                  typeRegistry.options.contains(KotlinTypeRegistry.Option.ValidationConstraints) &&
                    !(isProblemRoot && property.isBaseProblemProperty()),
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

    return TypeSpec
      .classBuilder(kotlinClassName())
      .addModifiers(KModifier.PUBLIC)
      .primaryConstructor(constructor)
      .apply {
        addJacksonPolymorphism(this@classTypeSpec)
        if (patchable) addPatchModelSupport()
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
                      if (typeRegistry.problemLibrary == KotlinProblemLibrary.QUARKUS &&
                        modelProperties.fields(this@classTypeSpec).any {
                          it.wireName == "status" && it.effective.allowedValues?.size == 1
                        }
                      ) {
                        // Removing the constant parameter exposes Quarkus's primitive status accessor.
                        add("statusCode")
                      }
                    }
                } else {
                  emptySet()
                },
              patchParameters =
                constructor.parameters
                  .filter {
                    (it.type as? ParameterizedTypeName)?.rawType in
                      setOf(PATCH_OP, UPDATE_OP)
                  }.mapTo(mutableSetOf()) { it.name },
              // Constant parameters are removed later; use the runtime's integer status accessor then.
              propertyNames =
                if (isProblemModel() &&
                  typeRegistry.problemLibrary == KotlinProblemLibrary.QUARKUS &&
                  modelProperties.fields(this@classTypeSpec).any {
                    it.wireName == "status" && it.effective.allowedValues?.size == 1
                  }
                ) {
                  mapOf("status" to "statusCode")
                } else {
                  emptyMap()
                },
            ) { it.kotlinTypeName() }
            .takeUnless {
              it.isEmpty()
            }?.let { checks ->
              val numericStatus =
                isProblemModel() &&
                  typeRegistry.problemLibrary == KotlinProblemLibrary.ZALANDO &&
                  modelProperties.fields(this@classTypeSpec).any {
                    it.wireName == "status" &&
                      it.effective.allowedValues?.size == 1
                  }
              addInitializerBlock(
                if (numericStatus) {
                  CodeBlock
                    .builder()
                    .addStatement(
                      "val status = this.status?.statusCode",
                    ).add(checks)
                    .build()
                } else {
                  checks
                },
              )
            }
        }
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
        if (isProblemRoot) {
          configureSourceProblemRootModel(this@classTypeSpec, inheritedProperties + localProperties)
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
          .filterNot { property -> isProblemRoot && property.isBaseProblemProperty() }
          .forEach { property ->
            val propertyBuilder =
              PropertySpec
                .builder(property.name.kotlinIdentifierName, property.modelPropertyTypeName(patchable))
                .addAnnotations(property.jacksonExternalDiscriminatorAnnotations(AnnotationSpec.UseSiteTarget.GET))
                .apply { if (!patchable) addAnnotations(property.jacksonInclusionAnnotations()) }
                .addAnnotations(property.modelValidationAnnotations(patchable = patchable))
                .mutable(patchable && !property.patchDiscriminator)
            addProperty(
              propertyBuilder
                .initializer(property.name.kotlinIdentifierName)
                .build(),
            )
          }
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

  private fun TypeSpec.Builder.configureSourceProblemRootModel(
    model: GeneratedModel,
    properties: List<GeneratedModelProperty>,
  ) {
    when (typeRegistry.problemLibrary) {
      KotlinProblemLibrary.QUARKUS -> {
        superclass(QUARKUS_HTTP_PROBLEM)
        addQuarkusHttpProblemAlias()
        addSuperclassConstructorParameter("%L", model.quarkusProblemBuilderCode(properties))
      }

      KotlinProblemLibrary.SUNDAY -> configureSundaySourceProblemRootModel(properties)
      KotlinProblemLibrary.ZALANDO -> configureZalandoSourceProblemRootModel(properties)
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

  private fun GeneratedModel.quarkusProblemBuilderCode(properties: List<GeneratedModelProperty>): CodeBlock {
    val builder = CodeBlock.builder()
    val propertiesByName = properties.associateBy { property -> property.name }

    builder.add("kotlin.run {\n").indent()
    builder.addStatement("val builder = %T.builder()", QUARKUS_HTTP_PROBLEM)
    propertiesByName["type"]?.let { property -> builder.addQuarkusProblemBuilderCall(property, "withType") }
    propertiesByName["title"]?.let { property -> builder.addQuarkusProblemBuilderCall(property, "withTitle") }
    propertiesByName["status"]?.let { property -> builder.addQuarkusProblemBuilderCall(property, "withStatus") }
    propertiesByName["detail"]?.let { property -> builder.addQuarkusProblemBuilderCall(property, "withDetail") }
    propertiesByName["instance"]?.let { property -> builder.addQuarkusProblemBuilderCall(property, "withInstance") }
    properties
      .filterNot { property -> property.isBaseProblemProperty() }
      .forEach { property ->
        val name = property.name.kotlinIdentifierName
        val wireName = property.serializationName ?: property.name
        if (property.problemConstructorTypeName().isNullable && !modelProperties.acceptsNull(property.type)) {
          builder.beginControlFlow("if (%N != null)", name)
          builder.addStatement("builder.with(%S, %N)", wireName, name)
          builder.endControlFlow()
        } else {
          builder.addStatement("builder.with(%S, %N)", wireName, name)
        }
      }
    builder.addStatement("builder")
    builder.unindent().add("}")

    return builder.build()
  }

  private fun CodeBlock.Builder.addQuarkusProblemBuilderCall(
    property: GeneratedModelProperty,
    methodName: String,
  ) {
    // Fixed fields have no constructor parameter after decoding defaults are applied.
    val constant = property.allowedValues?.singleOrNull()?.let { property.type.parameterDefaultCode(it) }
    if (constant != null) {
      addStatement("builder.%L(%L)", methodName, constant)
      return
    }
    val name = property.name.kotlinIdentifierName
    if (property.problemConstructorTypeName().isNullable) {
      beginControlFlow("if (%N != null)", name)
      addStatement("builder.%L(%N)", methodName, name)
      endControlFlow()
    } else {
      addStatement("builder.%L(%N)", methodName, name)
    }
  }

  private fun GeneratedModelProperty.problemConstructorTypeName(): TypeName =
    modelPropertyTypeName().let {
      if (defaultValue != null) it.copy(nullable = modelProperties.acceptsNull(type)) else it
    }

  private fun GeneratedModelProperty.constructorParameterSpec(
    effective: GeneratedModelProperty = this,
    declaresProperty: Boolean = false,
    problemDefaults: Boolean = false,
    patchable: Boolean = false,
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
              beanValidationTypes,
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
                  beanValidationTypes.valid,
                ).apply { if (parameterProperty) useSiteTarget(AnnotationSpec.UseSiteTarget.PARAM) }
                .build(),
            )
          }
        }
        addAnnotations(jacksonExternalDiscriminatorAnnotations(AnnotationSpec.UseSiteTarget.PARAM))
        if (serializationName != null ||
          name.kotlinIdentifierName != name ||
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
        if ((!effective.required || effective != this@constructorParameterSpec || effective.allowedValues != null) &&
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

  private fun GeneratedModel.enumCompanionType(): TypeSpec =
    TypeSpec
      .companionObjectBuilder()
      .addFunction(
        FunSpec
          .builder("fromValue")
          .apply {
            if (typeRegistry.options.contains(JacksonAnnotations)) {
              addAnnotation(JACKSON_JSON_CREATOR)
            }
          }.addAnnotation(ClassName("kotlin.jvm", "JvmStatic"))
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
      ).apply {
        if (generationMode == Server) {
          addFunction(
            FunSpec
              .builder("fromString")
              .addKdoc("Converts a REST parameter from its declared wire value.\n")
              .addAnnotation(ClassName("kotlin.jvm", "JvmStatic"))
              .addParameter("rawValue", STRING)
              .returns(kotlinClassName())
              .addStatement("return fromValue(rawValue)")
              .build(),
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
        if (typeRegistry.options.contains(JacksonAnnotations)) {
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
        if (typeRegistry.options.contains(JacksonAnnotations)) {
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
          addSuperinterface(beanValidationTypes.serializableModel)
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
                    beanValidationTypes.valid,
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
              if (typeRegistry.problemLibrary == KotlinProblemLibrary.SUNDAY &&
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
              beanValidationTypes.modelValidation,
              unionTypeName.nestedClass("CommonPropertiesValidation"),
            )
            nextControlFlow("catch (failure: %T)", beanValidationTypes.constraintViolationException)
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
              addStatement("return %L", case.model.unionCaseDecodeCode(unionTypeName, directCases))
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

  private fun TypeSpec.Builder.addJacksonPolymorphism(model: GeneratedModel) {
    if (!typeRegistry.options.contains(JacksonAnnotations)) {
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
    if (!typeRegistry.options.contains(JacksonAnnotations)) {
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

  private fun GeneratedModelProperty.propertySpec(patchable: Boolean = false): PropertySpec =
    PropertySpec
      .builder("`${name.kotlinIdentifierName}`", modelPropertyTypeName(patchable))
      .addAnnotations(jacksonExternalDiscriminatorAnnotations(AnnotationSpec.UseSiteTarget.GET))
      .apply { if (!patchable) addAnnotations(jacksonInclusionAnnotations()) }
      .addAnnotations(modelValidationAnnotations(patchable = patchable))
      .mutable(patchable && !patchDiscriminator)
      .build()

  private fun GeneratedModelProperty.jacksonInclusionAnnotations(): List<AnnotationSpec> =
    if (!required && !modelProperties.acceptsNull(type) && typeRegistry.options.contains(JacksonAnnotations)) {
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
    if (!typeRegistry.options.contains(JacksonAnnotations)) {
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

  private fun GeneratedModelProperty.modelPropertyTypeName(patchable: Boolean = false): TypeName =
    if (patchable && !patchDiscriminator) {
      val operation = if (patchDeletionAllowed == true) PATCH_OP else UPDATE_OP
      operation.parameterizedBy(type.kotlinTypeName().copy(nullable = false).withUseSiteValidationAnnotations(type))
    } else {
      type.kotlinTypeName().withUseSiteValidationAnnotations(type).copy(nullable = type.nullable || !required)
    }

  private fun TypeSpec.Builder.addPatchModelSupport() {
    addSuperinterface(PATCH)
    if (typeRegistry.options.contains(JacksonAnnotations)) {
      addAnnotation(
        AnnotationSpec.builder(JACKSON_JSON_INCLUDE).addMember("%T.NON_EMPTY", JACKSON_JSON_INCLUDE_INCLUDE).build(),
      )
    }
  }

  private fun GeneratedModel.patchableProperty(wireName: String): Boolean =
    inherits
      .mapNotNull(modelProperties::declarationModel)
      .firstOrNull { parent -> modelProperties.fields(parent).any { it.wireName == wireName } }
      ?.patchableProperty(wireName) ?: patchable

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

  private val GeneratedModel.hasInheritors: Boolean
    get() = directInheritors.isNotEmpty()

  private val GeneratedModel.directInheritors: List<GeneratedModel>
    get() =
      api.models.filter { model ->
        model.inherits.any { inherited -> inherited.modelOrNull(apiIndex) == this }
      }

  private val GeneratedModel.hasDiscriminatorFallbackSubclass: Boolean
    get() = typeRegistry.options.contains(JacksonAnnotations) && discriminatorFallbacks.containsKey(this)

  private val GeneratedModel.canGenerateSealedDiscriminatorFallbackHierarchy: Boolean
    get() =
      hasDiscriminatorFallbackSubclass &&
        directInheritors.all { inheritor ->
          inheritor.kotlinClassName().packageName == kotlinClassName().packageName
        }

  private val GeneratedModelProperty.wireName: String
    get() = serializationName ?: name

  private fun GeneratedProblem.problemType(): TypeSpec.Builder {
    val problemTypeName = typeName()
    val constructorBuilder =
      FunSpec
        .constructorBuilder()
        .apply {
          if (typeRegistry.options.contains(JacksonAnnotations)) {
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
          .builder(field.name.kotlinIdentifierName, field.problemTypeName(), KModifier.PUBLIC)
          .initializer(field.name.kotlinIdentifierName)
          .build(),
      )
    }

    if (typeRegistry.options.contains(JacksonAnnotations)) {
      typeBuilder.addAnnotation(
        AnnotationSpec
          .builder(JACKSON_JSON_TYPENAME)
          .addMember("%T.TYPE", problemTypeName)
          .build(),
      )
    }

    when (typeRegistry.problemLibrary) {
      KotlinProblemLibrary.QUARKUS -> configureQuarkusProblemType(typeBuilder, constructorBuilder)
      KotlinProblemLibrary.SUNDAY -> configureSundayProblemType(typeBuilder, constructorBuilder)
      KotlinProblemLibrary.ZALANDO -> configureZalandoProblemType(typeBuilder, constructorBuilder)
    }

    return typeBuilder
  }

  private fun GeneratedProblem.configureQuarkusProblemType(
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
          .builder("cause", Throwable::class.asTypeName().copy(nullable = true))
          .defaultValue("null")
          .build(),
      )

    typeBuilder
      .superclass(QUARKUS_HTTP_PROBLEM)
      .addQuarkusHttpProblemAlias()
      .primaryConstructor(constructorBuilder.addParameter(detailParameter()).build())
      .addSuperclassConstructorParameter("%L", quarkusProblemBuilderCode())
      .addInitializerBlock(
        CodeBlock
          .builder()
          .beginControlFlow("if (cause != null)")
          .addStatement("initCause(cause)")
          .endControlFlow()
          .build(),
      )
  }

  private fun GeneratedProblem.quarkusProblemBuilderCode(): CodeBlock {
    val builder = CodeBlock.builder()
    builder.add("run {\n").indent()
    builder.addStatement("val builder = %T.builder()", QUARKUS_HTTP_PROBLEM)
    builder.addStatement("builder.withType(TYPE_URI)")
    builder.addStatement("builder.withTitle(%S)", requiredTitle())
    builder.addStatement("builder.withStatus(%L)", requiredStatus())
    builder.addStatement("builder.withDetail(detail)")
    builder.beginControlFlow("if (instance != null)")
    builder.addStatement("builder.withInstance(instance)")
    builder.endControlFlow()
    fields.forEach { field ->
      val name = field.name.kotlinIdentifierName
      if (field.problemTypeName().isNullable) {
        builder.beginControlFlow("if (%N != null)", name)
        builder.addStatement("builder.with(%S, %N)", field.serializationName ?: field.name, name)
        builder.endControlFlow()
      } else {
        builder.addStatement("builder.with(%S, %N)", field.serializationName ?: field.name, name)
      }
    }
    builder.addStatement("builder")
    builder.unindent().add("}")
    return builder.build()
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

  private fun GeneratedTypeRef.namedTypeName(): TypeName {
    val model = modelOrNull(apiIndex)
    if (model?.target(preferredTargetId, "kotlin")?.typeName != null) {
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
      api.target(preferredTargetId, "kotlin")?.modelPackageName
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
    val owningServiceName = scope?.service
    if (owningServiceName != null) {
      val owningService =
        api.services.firstOrNull { service -> service.name == owningServiceName }
          ?: genError("Unknown scoped model service '$owningServiceName'")
      val ownerName = serviceTypeName(owningService)
      val modelPackageName = target(preferredTargetId, "kotlin")?.modelPackageName
      if (modelPackageName != null && modelPackageName != ownerName.packageName) {
        return ClassName(modelPackageName, name.toUpperCamelCase())
      }
      // Problem classes belong to the model artifact, which must not depend on a service-owned union.
      if (kind == GeneratedModel.Kind.UNION && aliases.any { it.modelOrNull(apiIndex)?.isProblemModel() == true }) {
        return ClassName(modelPackageName ?: ownerName.packageName, ownerName.simpleName + name.toUpperCamelCase())
      }
      return ownerName.nestedClass(name.toUpperCamelCase())
    }

    val target = target(preferredTargetId, "kotlin")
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

  private fun serviceTypeName(service: GeneratedService): ClassName {
    val servicePackageName =
      service.target(preferredTargetId, "kotlin")?.packageName

        ?: genError("No service package specified, one must be specified via options or in source IR")

    return ClassName.bestGuess("$servicePackageName.${service.typeSimpleName()}")
  }

  private data class GeneratedJaxRsService(
    val service: GeneratedService,
    val typeName: ClassName,
    val subresourcePath: String?,
  )

  private fun GeneratedProblem.typeName(): ClassName {
    val packageName =
      target(preferredTargetId, "kotlin")?.modelPackageName
        ?: genError("No model package specified, one must be specified via options or in source IR")

    return ClassName(packageName, name.toUpperCamelCase())
  }

  private val preferredTargetId: String
    get() =
      when (generationMode) {
        Client -> "kotlinClient"
        Server -> "kotlinServer"
      }

  private val GeneratedModel.isAliasLike: Boolean
    get() =
      (kind == GeneratedModel.Kind.SCALAR_ALIAS && !nominal) ||
        kind == GeneratedModel.Kind.ARRAY ||
        kind == GeneratedModel.Kind.MAP ||
        (kind == GeneratedModel.Kind.UNION && !isObjectUnionSealedInterface && nominalTypes.branches(this).isEmpty())

  private val GeneratedModel.isFreeformObject: Boolean
    get() =
      kind == GeneratedModel.Kind.OBJECT &&
        !modelProperties.isClosed(this) &&
        scope != null &&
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

  private fun GeneratedModel.unionCaseTypeName(unionTypeName: ClassName): ClassName =
    unionTypeName.nestedClass("${name.toUpperCamelCase()}Value")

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

  private companion object {
    const val SSE_CONTENT_TYPE = "text/event-stream"

    val fgaHeaderObjectAnnotation = ClassName("io.quarkiverse.zanzibar.annotations", "FGAHeaderObject")
    val fgaIgnoreAnnotation = ClassName("io.quarkiverse.zanzibar.annotations", "FGAIgnore")
    val fgaObjectAnnotation = ClassName("io.quarkiverse.zanzibar.annotations", "FGAObject")
    val fgaPathObjectAnnotation = ClassName("io.quarkiverse.zanzibar.annotations", "FGAPathObject")
    val fgaQueryObjectAnnotation = ClassName("io.quarkiverse.zanzibar.annotations", "FGAQueryObject")
    val fgaRelationAnnotation = ClassName("io.quarkiverse.zanzibar.annotations", "FGARelation")
    val fgaRequestObjectAnnotation = ClassName("io.quarkiverse.zanzibar.annotations", "FGARequestObject")
    val fgaUserTypeAnnotation = ClassName("io.quarkiverse.zanzibar.annotations", "FGAUserType")
    val applicationScopedAnnotation = ClassName("jakarta.enterprise.context", "ApplicationScoped")
    val jsonWebToken = ClassName("org.eclipse.microprofile.jwt", "JsonWebToken")
    val userExtractor = ClassName("io.quarkiverse.zanzibar", "UserExtractor")
    val fgaUser = userExtractor.nestedClass("User")
    val OPTIONAL = ClassName("java.util", "Optional")

    val asyncApiOperationMethods = setOf("PUBLISH", "SUBSCRIBE")
    val baseProblemProperties = setOf("type", "title", "status", "detail", "instance")
  }
}
