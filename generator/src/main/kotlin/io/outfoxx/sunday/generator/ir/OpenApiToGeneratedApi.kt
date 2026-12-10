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

package io.outfoxx.sunday.generator.ir

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import io.outfoxx.sunday.generator.GeneratedDocumentUri
import io.outfoxx.sunday.generator.GenerationMode
import io.outfoxx.sunday.generator.genError
import io.outfoxx.sunday.generator.utils.toLowerCamelCase
import io.outfoxx.sunday.generator.utils.toUpperCamelCase
import java.math.BigDecimal
import java.net.URI

/**
 * Converts OpenAPI 3.1 documents into Sunday generated API IR without using AMF.
 */
class OpenApiToGeneratedApi(
  private val options: GeneratedApiIrOptions = GeneratedApiIrOptions(),
) {

  /** Converts an OpenAPI source document into generated API IR. */
  @JvmOverloads
  fun convert(
    sourceUri: URI,
    documentLoader: OpenApiDocumentLoader = OpenApiDocumentLoader.create(options.openApiReferences),
  ): GeneratedApi = convertFragment(sourceUri, documentLoader).api

  /** Converts an OpenAPI source document into a generated API IR composition fragment. */
  @JvmOverloads
  fun convertFragment(
    sourceUri: URI,
    documentLoader: OpenApiDocumentLoader = OpenApiDocumentLoader.create(options.openApiReferences),
  ): GeneratedApiFragment {
    val document = OpenApiSourceDocument.read(sourceUri.toString(), documentLoader)
    val localModels = linkedMapOf<String, GeneratedModel>()
    val discriminatorValues = document.discriminatorValues()
    document.schemas.forEach { (name, schema) ->
      val model = document.generatedModel(name, schema, localModels, discriminatorValues)
      check(localModels.putIfAbsent(name, model) == null) { "Duplicate OpenAPI model name '$name'" }
    }

    val serviceFragments = document.serviceFragments(localModels)
    val auth =
      document.auth(
        document.security,
        zanzibar = document.rootZanzibar(),
        zanzibarUserSource = document.rootZanzibarUserSource(),
      )
    val generatedApi =
      GeneratedApi(
        name = document.title,
        placementScopes = document.source.placementScopes(document.location),
        quarkusConfig =
          GeneratedQuarkusConfig.read(
            document.source["x-sunday-quarkus-config"],
            "${document.location}#/x-sunday-quarkus-config",
          ),
        source = GeneratedSourceSpec(GeneratedSourceSpec.Kind.OPENAPI, document.location),
        services = serviceFragments.map { fragment -> fragment.service.copy(ownerUris = setOf(document.location)) },
        servers = document.effectiveServers(emptyMap<Any, Any>(), emptyMap<Any, Any>()),
        models = localModels.values.sortedBy { model -> model.name },
        problems = document.problems(),
        auth = auth,
        jaxrs = document.restClientJaxrs(),
        media = GeneratedMedia(),
        tags = document.tags(),
        documentation = documentation(description = document.info["description"] as? String),
      )

    val apiProblemBase = document.source.problemBaseUri()
    val problemBases = mutableMapOf(GeneratedDocumentUri.canonical(URI(document.location)) to apiProblemBase)
    val problemDocuments = document.resolution.documents.mapKeys { (uri, _) -> GeneratedDocumentUri.canonical(uri) }
    val resolvedApi =
      generatedApi.resolveSchemaProblemUris { model ->
        problemBases.getOrPut(GeneratedDocumentUri.canonical(URI(model.source.location))) {
          val captured = problemDocuments[GeneratedDocumentUri.canonical(URI(model.source.location))]
          val owner = captured?.let { ObjectMapper(YAMLFactory()).readValue(it.bytes, Map::class.java) }.orEmpty()
          owner.problemBaseUri(apiProblemBase)
        }
      }
    val patchApi = GeneratedPatchModels.materialize(resolvedApi, autoPatchable = options.autoPatchable)
    return GeneratedApiFragment(
      api = patchApi,
      apiId = document.compositionApiIdentity(),
      serviceIdentities = serviceFragments.associate { fragment -> fragment.service.name to fragment.identity },
      operationIdentities =
        serviceFragments
          .flatMap { fragment -> fragment.operationIdentities }
          .toMap(),
      modelIdentities =
        patchApi.models.associate { model ->
          model.name to GeneratedIdentity.native(model.name.replaceFirstChar { char -> char.lowercase() })
        },
    )
  }

  private fun OpenApiSourceDocument.serviceFragments(
    localModels: MutableMap<String, GeneratedModel>,
  ): List<ServiceFragment> =
    operationFragments(localModels)
      .groupBy { fragment -> fragment.seed }
      .mapNotNull { (seed, fragments) ->
        val operations = fragments.map { fragment -> fragment.operation }
        operations
          .takeIf { it.isNotEmpty() }
          ?.let {
            val serviceName = serviceName(seed.serviceLabel)
            require(
              seed.serviceTag == null ||
                listValue("tags").count { (it as? Map<*, *>)?.get("name") == seed.serviceTag } <= 1,
            ) {
              "Ambiguous service tag '${seed.serviceTag}' has multiple declarations"
            }
            val serviceJaxrsValues =
              fragments
                .mapNotNull { fragment -> fragment.serviceJaxrs }
                .distinct()
            require(serviceJaxrsValues.size <= 1) {
              "OpenAPI service '$serviceName' has conflicting x-sunday-jaxrs metadata. " +
                "Move REST client metadata to the API root, a single service tag, or align the operation metadata."
            }
            val serviceServers = fragments.map { it.servers }.distinct()
            require(serviceServers.size == 1) {
              "OpenAPI service '$serviceName' has incompatible server lists; group operations with the same effective servers together"
            }
            val selectedServers = serviceServers.single()
            ServiceFragment(
              service =
                GeneratedService(
                  name = serviceName,
                  placementTags = setOfNotNull(seed.serviceTag),
                  declarationUris =
                    listValue("tags")
                      .mapIndexedNotNull { index, tag ->
                        (tag as? Map<*, *>)
                          ?.takeIf {
                            it["name"] == seed.serviceTag
                          }?.let { location + "#/tags/$index" }
                      }.toSet(),
                  placementScopes =
                    source.placementScopes(location) +
                      listValue("tags").flatMapIndexed { index, tag ->
                        (tag as? Map<*, *>)
                          ?.takeIf { it["name"] == seed.serviceTag }
                          ?.placementScopes(location + "#/tags/$index")
                          .orEmpty()
                      },
                  placementDeclarations =
                    operations
                      .map { operation ->
                        GeneratedService.PlacementContribution(
                          operationUris = listOfNotNull(operation.declarationUri),
                          placementScopes =
                            operation.placementScopes.filter { it.declarationUri != operation.declarationUri } +
                              listValue("tags").flatMapIndexed { index, tag ->
                                (tag as? Map<*, *>)
                                  ?.takeIf { it["name"] == seed.serviceTag }
                                  ?.placementScopes(location + "#/tags/$index")
                                  .orEmpty()
                              },
                        )
                      }.takeIf {
                        operations.any { operation ->
                          operation.placementScopes.any { scope ->
                            scope.declarationUri != operation.declarationUri &&
                              (
                                scope.declarationUri.substringBefore('#') != location ||
                                  !URI(scope.declarationUri).fragment.isNullOrEmpty()
                              )
                          }
                        }
                      }.orEmpty(),
                  baseUri = selectedServers.firstOrNull()?.url,
                  baseUriParameters = selectedServers.firstOrNull()?.variables.orEmpty(),
                  servers = selectedServers,
                  operations = operations,
                  auth = auth(zanzibar = rootZanzibar()),
                  jaxrs = serviceJaxrsValues.singleOrNull(),
                  media = GeneratedMedia(),
                ),
              identity = seed.identity,
              operationIdentities =
                fragments.map { fragment ->
                  GeneratedOperationIdentityKey(serviceName, fragment.operation.id) to fragment.identity
                },
            )
          }
      }

  private fun OpenApiSourceDocument.operationFragments(
    localModels: MutableMap<String, GeneratedModel>,
  ): List<OperationFragment> =
    paths.flatMap { (path, pathItem) ->
      val pathParameters = pathItem.listValue("parameters").mapNotNull { value -> parameter(value) }
      val pathService = pathItem.stringValue("x-sunday-service")
      pathItem.operationMethods().mapNotNull { method ->
        val operation = pathItem.mapValue(method) ?: return@mapNotNull null
        if (operation.excluded() || excludedByTag(operation)) {
          return@mapNotNull null
        }
        val operationId = operation.generatedOperationId(method, path)
        val seed = serviceIdentitySeed(path, pathService, operation)
        val serviceJaxrs = serviceJaxrs(seed.serviceTag, pathItem, operation)
        val operationPolicy = operationPolicy(operation, pathItem)
        val operationJaxrs = pathItem.operationJaxrs().mergeWith(operation.operationJaxrs())
        OperationFragment(
          operation =
            GeneratedOperation(
              id = operationId,
              declarationUri =
                (operation as? OpenApiSourceObject)?.declarationUri ?: sourceDeclarationUri(
                  location,
                  "/paths/" + path.replace("~", "~0").replace("/", "~1") + "/" + method,
                ),
              placementScopes =
                source.placementScopes(location) +
                  (
                    (pathItem as? OpenApiSourceObject)?.placementScopes
                      ?: pathItem.placementScopes(location + "#/paths/" + path.replace("~", "~0").replace("/", "~1"))
                  ) +
                  (
                    (operation as? OpenApiSourceObject)?.placementScopes ?: operation.placementScopes(
                      location + "#/paths/" + path.replace("~", "~0").replace("/", "~1") + "/" + method,
                    )
                  ),
              method = method.uppercase(),
              path = path,
              parameters = pathParameters + operation.listValue("parameters").mapNotNull { value -> parameter(value) },
              requestBody = requestBody(operation, operationId, localModels),
              responses = responses(operation, operationId, seed.serviceLabel, localModels),
              problems = operation.problemRefs(),
              nullify = operation.nullify(),
              auth = auth(operation, operation.securityValue(), pathItem),
              media = GeneratedMedia(),
              policy = operationPolicy,
              jaxrs = operationJaxrs,
              streaming = operation.streaming(),
              deprecated = operation["deprecated"] == true,
              tags = operation.listValue("tags").mapNotNull { tag -> tag as? String },
              documentation = documentation(operation["summary"] as? String, operation["description"] as? String),
            ),
          identity = operation.compositionOperationIdentity(operationId),
          seed = seed,
          serviceJaxrs = serviceJaxrs,
          servers = effectiveServers(operation, pathItem),
        )
      }
    }

  private fun OpenApiSourceDocument.serviceJaxrs(
    serviceTag: String?,
    pathItem: Map<*, *>,
    operation: Map<*, *>,
  ): GeneratedJaxrs? =
    tagJaxrs(serviceTag)
      .mergeWith(pathItem.restClientJaxrs())
      .mergeWith(operation.restClientJaxrs())

  private fun OpenApiSourceDocument.tagJaxrs(serviceTag: String?): GeneratedJaxrs? =
    serviceTag
      ?.let { tagName ->
        listValue("tags")
          .mapNotNull { tag -> tag as? Map<*, *> }
          .firstOrNull { tag -> tag["name"] == tagName }
      }?.restClientJaxrs()

  private fun OpenApiSourceDocument.operationPolicy(
    operation: Map<*, *>,
    pathItem: Map<*, *>,
  ): GeneratedPolicy? =
    tagPolicy(operation)
      .mergeWith(pathItem.policy())
      .mergeWith(operation.policy())

  private fun OpenApiSourceDocument.tagPolicy(operation: Map<*, *>): GeneratedPolicy? {
    val tagPolicies =
      operation
        .listValue("tags")
        .mapNotNull { tag -> tag as? String }
        .mapNotNull { tagName ->
          listValue("tags")
            .mapNotNull { tag -> tag as? Map<*, *> }
            .firstOrNull { tag -> tag["name"] == tagName }
            ?.policy()
        }.distinct()

    return tagPolicies.reduceOrNull { base, peer ->
      base.merge(peer) { left, right -> left.merge(right, rejectConflicts = true) }
    }
  }

  private fun OpenApiSourceDocument.parameter(value: Any?): GeneratedParameter? {
    val parameter = value as? Map<*, *> ?: return null
    if (parameter.excluded()) {
      return null
    }
    val wireName = parameter["name"] as? String ?: return null
    val generatedName = wireName.toLowerCamelCase()
    val schema = parameter.mapValue("schema").orEmpty()
    val effectiveSchema = resolveSchema(schema)
    val location =
      when (parameter["in"] as? String) {
        "path" -> GeneratedParameter.Location.PATH
        "query" -> GeneratedParameter.Location.QUERY
        "header" -> GeneratedParameter.Location.HEADER
        "cookie" -> GeneratedParameter.Location.COOKIE
        else -> return null
      }
    val examples = parameter.examples()
    return GeneratedParameter(
      name = generatedName,
      location = location,
      type = schemaTypeRef(schema, generatedName.toUpperCamelCase(), null),
      required = parameter["required"] == true,
      serializationName = wireName.takeUnless { it == generatedName },
      defaultValue = effectiveSchema["default"],
      constantValue = effectiveSchema.constantValue(),
      encoding = parameter.encoding(location),
      validation = validation(effectiveSchema),
      examples = examples,
      deprecated = parameter["deprecated"] == true,
      documentation = documentation(description = parameter["description"] as? String),
    )
  }

  private fun OpenApiSourceDocument.requestBody(
    operation: Map<*, *>,
    operationId: String,
    localModels: MutableMap<String, GeneratedModel>,
  ): GeneratedPayload? {
    val requestBody = operation.mapValue("requestBody") ?: return null
    if (requestBody.excluded()) {
      return null
    }
    val content = requestBody.content()
    val multipart = content.keys.firstOrNull { it.substringBefore(';').trim().equals("multipart/form-data", true) }
    val payloads =
      content.mapNotNull { (mediaType, media) ->
        val schema = media.mapValue("schema") ?: return@mapNotNull null
        GeneratedPayloadOption(
          type =
            schemaTypeRef(
              schema,
              (operationId.toUpperCamelCase() + "RequestBody").takeIf { mediaType == multipart },
              null,
              localModels,
            ),
          mediaTypes = listOf(mediaType),
        )
      }
    val firstPayload = payloads.firstOrNull() ?: return null
    return GeneratedPayload(
      type = firstPayload.type,
      mediaTypes = payloads.mapNotNull { payload -> payload.mediaTypes.firstOrNull() },
      payloads = payloads.takeIf { it.size > 1 }.orEmpty(),
      examples = content.flatMap { (mediaType, media) -> media.examples(mediaType) },
      streaming = requestBody.modeFlag("x-sunday-streaming"),
      required = requestBody["required"] == true,
      multipartEncoding =
        content[multipart]
          ?.mapValue("encoding")
          .orEmpty()
          .entries
          .associate { (property, encoding) ->
            property.toString() to
              (encoding as? Map<*, *>).orEmpty().entries.associate { it.key.toString() to it.value }
          },
      documentation = documentation(description = requestBody["description"] as? String),
    )
  }

  private fun OpenApiSourceDocument.responses(
    operation: Map<*, *>,
    operationId: String,
    serviceLabel: String,
    localModels: MutableMap<String, GeneratedModel>,
  ): List<GeneratedResponse> =
    operation
      .mapValue("responses")
      .orEmpty()
      .mapNotNull { (statusValue, responseValue) ->
        val status = statusValue as? String ?: return@mapNotNull null
        val response = responseValue as? Map<*, *> ?: return@mapNotNull null
        val content = response.content()
        val responseScope =
          GeneratedModelScope(
            service = serviceName(serviceLabel),
            operation = operationId,
            usage = GeneratedModelScope.Usage.RESPONSE_BODY,
            status = status.toIntOrNull(),
          )
        val payloads =
          content.mapNotNull { (mediaType, media) ->
            val schema = media.mapValue("schema") ?: return@mapNotNull null
            GeneratedPayloadOption(
              type =
                schemaTypeRef(
                  schema,
                  operationId.toUpperCamelCase() + "ResponseBody",
                  responseScope,
                  localModels,
                ),
              mediaTypes = listOf(mediaType),
            )
          }
        val groupedPayloads = payloads.groupByType()
        val firstPayload = groupedPayloads.firstOrNull()
        GeneratedResponse(
          status = status.toIntOrNull(),
          type = firstPayload?.type,
          mediaTypes = firstPayload?.mediaTypes.orEmpty(),
          payloads = groupedPayloads.takeIf { it.size > 1 }.orEmpty(),
          headers =
            response.mapValue("headers").orEmpty().mapNotNull { (name, header) ->
              headerParameter(name, header)
            },
          examples = content.flatMap { (mediaType, media) -> media.examples(mediaType) },
          documentation = documentation(description = response["description"] as? String),
          streaming = response.modeFlag("x-sunday-streaming"),
        )
      }

  private fun OpenApiSourceDocument.schemaTypeRef(
    schema: Map<*, *>,
    nameHint: String?,
    scope: GeneratedModelScope?,
    localModels: MutableMap<String, GeneratedModel>? = null,
  ): GeneratedTypeRef {
    val analyzed = analysis.analyze(schema)
    val effective = analyzed.effective
    val projection = analyzed.projection
    val nullable = analyzed.nullable
    analyzed.canonicalReference?.let { return GeneratedTypeRef.named(it, nullable = nullable) }

    if (projection != null) {
      return schemaTypeRef(projection.schema, nameHint, scope, localModels).copy(nullable = projection.nullable)
    }
    val oneOf = effective.listValue("oneOf")
    val anyOf = effective.listValue("anyOf")
    if (oneOf.isNotEmpty() || anyOf.isNotEmpty()) {
      val branches = (oneOf.ifEmpty { anyOf }).mapNotNull { branch -> branch as? Map<*, *> }
      if (nameHint != null && localModels != null) {
        val name = modelNames.allocate(schema, nameHint, scope)
        emitInlineModel(name, localModels) { generatedModel(name, schema, localModels, discriminatorValues(), scope) }
        return GeneratedTypeRef.named(name, scope = scope)
      }
      return GeneratedTypeRef(
        kind = GeneratedTypeRef.Kind.UNION,
        name = "union",
        arguments = branches.map { branch -> schemaTypeRef(branch, null, null, localModels) },
      )
    }

    if (effective.isUnconstrainedSchema()) {
      return scalar("any", nullable = nullable)
    }

    val type = effective.schemaType()
    return when (type) {
      "array" ->
        GeneratedTypeRef(
          kind = GeneratedTypeRef.Kind.ARRAY,
          name = "array",
          nullable = nullable,
          arguments =
            listOf(
              effective.mapValue("items")?.let { schemaTypeRef(it, nameHint?.let { "${it}Item" }, scope, localModels) }
                ?: scalar("any"),
            ),
          collection = GeneratedCollectionKind.SET.takeIf { effective["uniqueItems"] == true },
        )

      "object", null -> {
        val properties = effective.mapValue("properties").orEmpty()
        val additionalProperties = effective["additionalProperties"]
        val inlineNameHint =
          nameHint ?: "PatternObject".takeIf { effective.mapValue("patternProperties").orEmpty().isNotEmpty() }
        when {
          properties.isEmpty() &&
            effective.mapValue("patternProperties").orEmpty().isEmpty() &&
            additionalProperties == true ->
            GeneratedTypeRef(
              kind = GeneratedTypeRef.Kind.MAP,
              name = "object",
              nullable = nullable,
              arguments = listOf(scalar("any", nullable = true)),
            )

          properties.isEmpty() &&
            effective.mapValue("patternProperties").orEmpty().isEmpty() &&
            additionalProperties is Map<*, *> ->
            GeneratedTypeRef(
              kind = GeneratedTypeRef.Kind.MAP,
              name = "object",
              nullable = nullable,
              arguments =
                listOf(
                  schemaTypeRef(additionalProperties, nameHint?.let { "${it}Value" }, scope, localModels),
                ),
            )

          inlineNameHint != null && localModels != null -> {
            val name = modelNames.allocate(schema, inlineNameHint, scope)
            emitInlineModel(
              name,
              localModels,
            ) { generatedModel(name, schema, localModels, discriminatorValues(), scope) }
            GeneratedTypeRef.named(name, nullable = nullable, scope = scope)
          }

          else -> scalar("object", nullable = nullable)
        }
      }

      "string" ->
        if ((effective["format"] as? String) == "binary") {
          scalar("file", nullable = nullable, format = "binary")
        } else {
          scalar("string", nullable = nullable, format = effective["format"] as? String)
        }

      "integer" -> scalar("integer", nullable = nullable, format = effective["format"] as? String)
      "number" -> scalar("number", nullable = nullable, format = effective["format"] as? String)
      "boolean" -> scalar("boolean", nullable = nullable)
      "null" -> scalar("any", nullable = true)
      else -> scalar("any", nullable = nullable)
    }
  }

  private fun OpenApiSourceDocument.emitInlineModel(
    name: String,
    localModels: MutableMap<String, GeneratedModel>,
    generate: () -> GeneratedModel,
  ) {
    if (name in localModels || !emittingInlineModels.add(name)) return
    try {
      localModels[name] = generate()
    } finally {
      emittingInlineModels.remove(name)
    }
  }

  private fun OpenApiSourceDocument.generatedModel(
    name: String,
    schema: Map<*, *>,
    localModels: MutableMap<String, GeneratedModel>,
    discriminatorValues: Map<String, String>,
    scope: GeneratedModelScope? = null,
  ): GeneratedModel =
    generatedModelDeclaration(name, schema, localModels, discriminatorValues, scope).let { model ->
      val declaration = declarationTypeSchema(schema)
      model.copy(
        source =
          GeneratedSourceSpec(
            GeneratedSourceSpec.Kind.OPENAPI,
            (schema as? OpenApiSchema)?.declarationUri?.substringBefore('#') ?: location,
          ),
        declarationUri = (schema as? OpenApiSchema)?.declarationUri,
        placementScopes = (schema as? OpenApiSchema)?.placementScopes.orEmpty(),
        targets = declaration.languageTypeTargets("OpenAPI model '$name'"),
        swiftIdentity = declaration.swiftIdentity("OpenAPI model '$name'"),
        patchable =
          GeneratedPatchModels.annotation(
            analysis.analyze(schema).model.schema["x-sunday-patchable"],
            "OpenAPI model '$name'",
          ),
        tolerance =
          GeneratedTolerance.parse(
            analysis.analyze(schema).model.schema["x-sunday-tolerance"],
            "OpenAPI model '$name' x-sunday-tolerance",
          ) ?: model.tolerance,
      )
    }

  // Type mappings describe this declaration, not the contracts contributed by allOf parents.
  private fun OpenApiSourceDocument.declarationTypeSchema(
    schema: Map<*, *>,
    visited: Set<String> = emptySet(),
  ): Map<*, *> {
    val reference = OpenApiSchemaReferences.name(schema) ?: return schema
    if (reference in visited) return schema
    val target = schemas[reference] ?: return schema
    return declarationTypeSchema(target, visited + reference) + schema
  }

  private fun OpenApiSourceDocument.generatedModelDeclaration(
    name: String,
    schema: Map<*, *>,
    localModels: MutableMap<String, GeneratedModel>,
    discriminatorValues: Map<String, String>,
    scope: GeneratedModelScope? = null,
  ): GeneratedModel {
    val analyzed = analysis.analyze(schema)
    analyzed.collapsedAlias?.let { target ->
      return GeneratedModel(
        source =
          GeneratedSourceSpec(
            GeneratedSourceSpec.Kind.OPENAPI,
            (schema as? OpenApiSchema)?.declarationUri?.substringBefore('#') ?: location,
          ),
        name = name,
        kind = GeneratedModel.Kind.SCALAR_ALIAS,
        nominal = schema["x-sunday-wrapper-type"] == true,
        scope = scope,
        aliases = listOf(GeneratedTypeRef.named(target, nullable = analyzed.nullable)),
        documentation = documentation(description = schema["description"] as? String),
        examples = schema.examples(),
        deprecated = schema["deprecated"] == true,
      )
    }
    val composed = analyzed.model
    val resolved = composed.schema
    val oneOf = resolved.listValue("oneOf").mapNotNull { it as? Map<*, *> }
    val anyOf = resolved.listValue("anyOf").mapNotNull { it as? Map<*, *> }

    analyzed.projection?.let { projection ->
      val payload = projection.schema
      val model =
        if (OpenApiSchemaReferences.canonicalName(payload) != null) {
          GeneratedModel(
            source =
              GeneratedSourceSpec(
                GeneratedSourceSpec.Kind.OPENAPI,
                (schema as? OpenApiSchema)?.declarationUri?.substringBefore('#') ?: location,
              ),
            name = name,
            kind = GeneratedModel.Kind.SCALAR_ALIAS,
            nominal = schema["x-sunday-wrapper-type"] == true,
            scope = scope,
            aliases = listOf(schemaTypeRef(payload, null, null, localModels).copy(nullable = projection.nullable)),
            validation = validation(resolveSchema(payload)),
            documentation = documentation(description = resolved["description"] as? String),
            examples = resolved.examples(),
            deprecated = resolved["deprecated"] == true,
          )
        } else {
          generatedModel(name, payload, localModels, discriminatorValues, scope)
        }
      return if (model.kind == GeneratedModel.Kind.SCALAR_ALIAS) {
        model.copy(aliases = model.aliases.map { it.copy(nullable = projection.nullable) })
      } else {
        model
      }
    }

    val nullable = analyzed.nullable
    return when {
      oneOf.isNotEmpty() || anyOf.isNotEmpty() ->
        generatedUnionModel(
          name,
          resolved,
          oneOf.ifEmpty {
            anyOf
          },
          scope,
          localModels,
        )
      resolved["enum"] is List<*> -> {
        val values = resolved.listValue("enum").mapNotNull { it?.toString() }
        GeneratedModel(
          source =
            GeneratedSourceSpec(
              GeneratedSourceSpec.Kind.OPENAPI,
              (schema as? OpenApiSchema)?.declarationUri?.substringBefore('#') ?: location,
            ),
          name = name,
          kind = GeneratedModel.Kind.ENUM,
          scope = scope,
          values = values,
          enumValueNames = resolved.enumValueNames(name, values),
          unknownValue = resolved.unknownEnumValue(name, values),
          documentation = documentation(description = resolved["description"] as? String),
        )
      }

      resolved.isUnconstrainedSchema() ->
        GeneratedModel(
          source =
            GeneratedSourceSpec(
              GeneratedSourceSpec.Kind.OPENAPI,
              (schema as? OpenApiSchema)?.declarationUri?.substringBefore('#') ?: location,
            ),
          name = name,
          kind = GeneratedModel.Kind.SCALAR_ALIAS,
          nominal = schema["x-sunday-wrapper-type"] == true,
          scope = scope,
          aliases = listOf(scalar("any", nullable = nullable)),
          documentation = documentation(description = resolved["description"] as? String),
          examples = resolved.examples(),
          deprecated = resolved["deprecated"] == true,
        )

      resolved.schemaType() == "array" ->
        GeneratedModel(
          source =
            GeneratedSourceSpec(
              GeneratedSourceSpec.Kind.OPENAPI,
              (schema as? OpenApiSchema)?.declarationUri?.substringBefore('#') ?: location,
            ),
          name = name,
          kind = GeneratedModel.Kind.ARRAY,
          scope = scope,
          aliases =
            listOf(
              resolved.mapValue("items")?.let { schemaTypeRef(it, "${name}Item", scope, localModels) } ?: scalar("any"),
            ),
          collection = GeneratedCollectionKind.SET.takeIf { resolved["uniqueItems"] == true },
          validation = validation(resolved),
          documentation = documentation(description = resolved["description"] as? String),
        )

      resolved.isScalarAliasModel() ->
        GeneratedModel(
          source =
            GeneratedSourceSpec(
              GeneratedSourceSpec.Kind.OPENAPI,
              (schema as? OpenApiSchema)?.declarationUri?.substringBefore('#') ?: location,
            ),
          name = name,
          kind = GeneratedModel.Kind.SCALAR_ALIAS,
          nominal = schema["x-sunday-wrapper-type"] == true,
          scope = scope,
          aliases = listOf(schemaTypeRef(resolved, null, null, localModels)),
          validation = validation(resolved),
          documentation = documentation(description = resolved["description"] as? String),
          examples = resolved.examples(),
          deprecated = resolved["deprecated"] == true,
        )

      resolved.isMapModel() ->
        GeneratedModel(
          source =
            GeneratedSourceSpec(
              GeneratedSourceSpec.Kind.OPENAPI,
              (schema as? OpenApiSchema)?.declarationUri?.substringBefore('#') ?: location,
            ),
          name = name,
          kind = GeneratedModel.Kind.MAP,
          scope = scope,
          aliases =
            listOf(
              (resolved["additionalProperties"] as? Map<*, *>)?.let {
                schemaTypeRef(
                  it,
                  "${name}Value",
                  scope,
                  localModels,
                )
              }
                ?: scalar("any", nullable = true),
            ),
          additionalProperties = additionalProperties(name, resolved, localModels, scope),
          documentation = documentation(description = resolved["description"] as? String),
        )

      else -> {
        val required = resolved.listValue("required").filterIsInstance<String>().toSet()
        GeneratedModel(
          source =
            GeneratedSourceSpec(
              GeneratedSourceSpec.Kind.OPENAPI,
              (schema as? OpenApiSchema)?.declarationUri?.substringBefore('#') ?: location,
            ),
          name = name,
          kind = GeneratedModel.Kind.OBJECT,
          scope = scope,
          properties = properties(composed.localSchema, name, required, localModels, composed.inheritedProperties),
          closed = true.takeIf { resolved["additionalProperties"] == false },
          patternProperties = patternProperties(name, resolved, localModels),
          additionalProperties = additionalProperties(name, resolved, localModels, scope),
          inherits = composed.parents.map(GeneratedTypeRef::named),
          discriminator = resolved.discriminatorProperty(),
          discriminatorMappings = resolved.objectDiscriminatorMappings(),
          discriminatorValue = discriminatorValues[name],
          documentation = documentation(description = resolved["description"] as? String),
          examples = resolved.examples(),
          deprecated = resolved["deprecated"] == true,
        )
      }
    }
  }

  private fun OpenApiSourceDocument.generatedUnionModel(
    name: String,
    schema: Map<*, *>,
    branches: List<Map<*, *>>,
    scope: GeneratedModelScope?,
    localModels: MutableMap<String, GeneratedModel>,
  ): GeneratedModel {
    val generatedProperties =
      properties(
        schema,
        name,
        schema.listValue("required").filterIsInstance<String>().toSet(),
        localModels,
      )
    val generatedAdditionalProperties = additionalProperties(name, schema, localModels, scope)
    val generatedPatternProperties = patternProperties(name, schema, localModels)
    val unmodeledRequirements =
      schema.listValue("required").filterIsInstance<String>().toSet() -
        generatedProperties.map { it.serializationName ?: it.name }.toSet()
    val aliases =
      branches.mapIndexed { index, branch ->
        val branchAnalysis = analysis.analyze(branch)
        // Union validators cover declared properties; other required fields must be enforced by the payload.
        val caseSchema =
          if (schema["oneOf"] != null &&
            branchAnalysis.canonicalReference != null &&
            branchAnalysis.effective.listValue("required").containsAll(unmodeledRequirements)
          ) {
            branch
          } else {
            analysis.unionBranch(schema, branch)
          }
        schemaTypeRef(caseSchema, "${name}Case${index + 1}", scope, localModels)
      }
    val replacements =
      branches
        .zip(aliases)
        .mapNotNull { (branch, alias) ->
          analysis
            .analyze(branch)
            .canonicalReference
            ?.takeUnless { it == alias.name }
            ?.let { it to alias }
        }.toMap()
    val mappings = schema.objectDiscriminatorMappings()
    // Implicit selectors retain their declared names when constraints allocate replacement cases.
    val implicitMappings =
      if (schema.discriminatorProperty() != null) {
        replacements.filterKeys { original -> mappings.values.none { it.name == original } }
      } else {
        emptyMap()
      }
    return GeneratedModel(
      source =
        GeneratedSourceSpec(
          GeneratedSourceSpec.Kind.OPENAPI,
          (schema as? OpenApiSchema)?.declarationUri?.substringBefore('#') ?: location,
        ),
      name = name,
      kind = GeneratedModel.Kind.UNION,
      unionMode = if (schema["oneOf"] != null) GeneratedModel.UnionMode.ONE_OF else GeneratedModel.UnionMode.ANY_OF,
      scope = scope,
      properties = generatedProperties,
      closed = true.takeIf { schema["additionalProperties"] == false },
      additionalProperties = generatedAdditionalProperties,
      patternProperties = generatedPatternProperties,
      aliases = aliases,
      discriminator = schema.discriminatorProperty(),
      discriminatorMappings =
        implicitMappings + mappings.mapValues { (_, target) -> replacements[target.name] ?: target },
      documentation = documentation(description = schema["description"] as? String),
    )
  }

  private fun Map<*, *>.objectDiscriminatorMappings(): Map<String, GeneratedTypeRef> =
    mapValue("discriminator")
      ?.mapValue("mapping")
      .orEmpty()
      .mapNotNull { (value, ref) ->
        val discriminatorValue = value as? String ?: return@mapNotNull null
        val modelName = (ref as? String)?.substringAfterLast('/') ?: return@mapNotNull null
        discriminatorValue to GeneratedTypeRef.named(modelName)
      }.toMap()

  private fun OpenApiSourceDocument.properties(
    schema: Map<*, *>,
    modelName: String,
    required: Set<String>,
    localModels: MutableMap<String, GeneratedModel>,
    inheritedProperties: Map<String, OpenApiSchemaComposition.PropertyDeclaration> = emptyMap(),
  ): List<GeneratedModelProperty> =
    schema
      .mapValue("properties")
      .orEmpty()
      .map { (wireNameValue, propertyValue) ->
        val wireName = wireNameValue as String
        val propertySchema = (propertyValue as? Map<*, *>).orEmpty()
        val property = resolveSchema(propertySchema)
        val inherited = inheritedProperties[wireName]
        val inheritedSchema = inherited?.schema
        val generatedName = wireName.toLowerCamelCase()
        val declaringModel = inherited?.modelName ?: modelName
        val declaringWireName = inherited?.wireName ?: wireName
        val typeNameHint = declaringModel + declaringWireName.toLowerCamelCase().toUpperCamelCase()
        val declarationType =
          declarationTypes.getOrPut(declaringModel to declaringWireName) {
            schemaTypeRef(inheritedSchema ?: propertySchema, typeNameHint, null, localModels)
          }
        GeneratedModelProperty(
          name = generatedName,
          type = declarationType.copy(nullable = analysis.analyze(propertySchema).nullable),
          required = required.contains(wireName),
          serializationName = wireName.takeUnless { it == generatedName },
          defaultValue =
            when (val default = property["default"]) {
              is List<*> -> jsonMapper.writeValueAsString(default)
              else -> default?.toString()
            },
          validation = validation(property),
          examples = property.examples(),
          readOnly = property["readOnly"] == true,
          writeOnly = property["writeOnly"] == true,
          deprecated = property["deprecated"] == true,
          documentation = documentation(description = property["description"] as? String),
          allowedValues =
            property.allowedValues().takeIf {
              if (inheritedSchema != null) {
                it != resolveSchema(inheritedSchema).allowedValues()
              } else {
                analysis.analyze(propertySchema).canonicalReference == null
              }
            },
        )
      }

  private fun Map<*, *>.allowedValues(): List<Any?>? =
    when {
      containsKey("const") -> listOf(this["const"])
      this["enum"] is List<*> -> this["enum"] as List<*>
      else -> null
    }?.takeIf { values -> values.all { it == null || it is String || it is Number || it is Boolean } }

  private fun OpenApiSourceDocument.patternProperties(
    owner: String,
    schema: Map<*, *>,
    localModels: MutableMap<String, GeneratedModel>,
  ): List<GeneratedPatternProperty> =
    schema.mapValue("patternProperties").orEmpty().entries.mapIndexed { index, (pattern, value) ->
      val propertySchema = value as? Map<*, *> ?: error("Pattern property '$pattern' must be a schema")
      val effective = resolveSchema(propertySchema)
      val hint = "${owner}Pattern${index + 1}"
      GeneratedPatternProperty(
        pattern = pattern as String,
        type = schemaTypeRef(propertySchema, hint, null, localModels),
        validation = validation(effective),
        allowedValues = effective.allowedValues(),
        documentation = documentation(description = effective["description"] as? String),
      )
    }

  private fun OpenApiSourceDocument.additionalProperties(
    owner: String,
    schema: Map<*, *>,
    localModels: MutableMap<String, GeneratedModel>,
    scope: GeneratedModelScope?,
  ): GeneratedAdditionalProperties? =
    when (val additionalProperties = schema["additionalProperties"]) {
      true -> GeneratedAdditionalProperties(allowed = true)
      false -> GeneratedAdditionalProperties(allowed = false)
      is Map<*, *> -> {
        val effective = resolveSchema(additionalProperties)
        GeneratedAdditionalProperties(
          allowed = true,
          type = schemaTypeRef(additionalProperties, "${owner}Value", scope, localModels),
          validation = validation(effective),
          allowedValues = effective.allowedValues(),
          documentation = documentation(description = effective["description"] as? String),
        )
      }

      else -> null
    }

  // Referenced problem libraries inherit the importing API's base unless they define their own.
  private fun Map<*, *>.problemBaseUri(fallback: URI = URI("")): URI {
    val server = (this["servers"] as? List<*>)?.firstOrNull() as? Map<*, *>
    val serverDefaults =
      (server?.get("variables") as? Map<*, *>).orEmpty().mapValues { (_, value) ->
        (value as? Map<*, *>)?.get("default")?.toString().orEmpty()
      }
    val params =
      (serverDefaults + mapValue("x-sunday-problemUriParams").orEmpty().mapValues { it.value.toString() })
        .mapKeys { it.key.toString() }
    val serverBase = resolveProblemBaseUri(server?.get("url") as? String, params, fallback)
    return resolveProblemBaseUri(stringValue("x-sunday-problemBaseUri"), params, serverBase)
  }

  private fun OpenApiSourceDocument.problems(): List<GeneratedProblem> {
    val problemBaseUri = source.problemBaseUri()
    return mapValue("x-sunday-problemTypes")
      .orEmpty()
      .mapNotNull { (sourceNameValue, value) ->
        val sourceName = sourceNameValue as? String ?: return@mapNotNull null
        val problem = value as? Map<*, *> ?: return@mapNotNull null
        val name = sourceName.toUpperCamelCase() + "Problem"
        val typeUri = problemBaseUri.resolve("./$sourceName").toString()
        val customFields =
          problem.mapValue("custom").orEmpty().map { (fieldName, typeName) ->
            GeneratedModelProperty(
              name = (fieldName as String).toLowerCamelCase(),
              type = scalar(typeName.toString()),
              serializationName = fieldName.takeUnless { it == fieldName.toLowerCamelCase() },
            )
          }
        val status = (problem["status"] as? Number)?.toInt()
        val title = problem["title"] as? String
        val detail = problem["detail"] as? String
        GeneratedProblem(
          name = name,
          sourceName = sourceName,
          declarationUri =
            sourceDeclarationUri(
              location,
              "/x-sunday-problemTypes/" + sourceName.replace("~", "~0").replace("/", "~1"),
            ),
          placementScopes =
            source.placementScopes(location) +
              problem.placementScopes(
                location + "#/x-sunday-problemTypes/" + sourceName.replace("~", "~0").replace("/", "~1"),
              ),
          source = GeneratedSourceSpec(GeneratedSourceSpec.Kind.OPENAPI, location),
          typeUri = typeUri,
          status = status,
          title = title,
          detail = detail,
          statusBindings =
            status
              ?.let {
                listOf(GeneratedProblemStatusBinding(status = it, typeUri = typeUri, title = title, detail = detail))
              }.orEmpty(),
          payload =
            GeneratedProblemPayload(
              type = GeneratedTypeRef.named(name),
              mediaTypes = listOf("application/problem+json"),
              fields =
                listOf(
                  GeneratedModelProperty("type", scalar("string"), required = true),
                  GeneratedModelProperty("title", scalar("string"), required = true),
                  GeneratedModelProperty("status", scalar("integer"), required = true),
                  GeneratedModelProperty("detail", scalar("string")),
                  GeneratedModelProperty("instance", scalar("string")),
                ) + customFields,
            ),
          fields = customFields,
          documentation = documentation(summary = title, description = detail),
        )
      }
  }

  private fun OpenApiSourceDocument.auth(
    security: List<Any?>? = this.security,
    zanzibar: Map<String, String> = mapOf(),
    zanzibarUserSource: GeneratedZanzibarUserSource? = null,
    selection: GeneratedEnvironment<GeneratedSecuritySelection>? = source.securitySelection(),
  ): GeneratedAuth? {
    val requirements =
      security.orEmpty().map { requirement ->
        (requirement as? Map<*, *> ?: genError("OpenAPI security alternatives must be objects")).securityRequirement()
      }
    val schemeNames = requirements.flatMap { requirement -> requirement.schemes }.distinct()
    val schemes = schemeNames.mapNotNull { name -> securityScheme(name) }
    return GeneratedAuth(
      schemes = schemeNames,
      requirements = requirements,
      securitySchemes = schemes,
      zanzibar = zanzibar,
      zanzibarUserSource = zanzibarUserSource,
      securityOverride = security != null,
      selection = selection,
    ).takeUnless { it == GeneratedAuth() }
  }

  private fun Map<*, *>.securityRequirement(): GeneratedSecurityRequirement =
    GeneratedSecurityRequirement(
      schemes = keys.mapNotNull { it as? String },
      permissions =
        entries
          .associate { (name, value) ->
            (name as? String ?: genError("Security requirement scheme names must be strings")) to
              ((value as? List<*>) ?: genError("Security requirement '$name' must contain a permission list"))
                .map { it as? String ?: genError("Security requirement '$name' permissions must be strings") }
          }.filterValues { it.isNotEmpty() },
    )

  private fun OpenApiSourceDocument.securityScheme(name: String): GeneratedSecurityScheme? {
    val scheme = securitySchemes[name] ?: return null
    val type = scheme["type"] as? String
    val parameter =
      if (type == "apiKey") {
        val wireName =
          (scheme["name"] as? String)?.takeIf { it.isNotBlank() }
            ?: genError("API key security scheme '$name' must declare its parameter name")
        GeneratedParameter(
          name = wireName.toLowerCamelCase(),
          location =
            when (scheme["in"] as? String) {
              "query" -> GeneratedParameter.Location.QUERY
              "cookie" -> GeneratedParameter.Location.COOKIE
              "header" -> GeneratedParameter.Location.HEADER
              else -> genError("API key security scheme '$name' must use header, query, or cookie location")
            },
          type = scalar("string"),
          required = true,
          serializationName = wireName.takeUnless { it == it.toLowerCamelCase() },
        )
      } else {
        null
      }
    return GeneratedSecurityScheme(
      name = name,
      type = if (type == "apiKey") "Api Key" else type,
      scheme = scheme["scheme"] as? String,
      bearerFormat = scheme["bearerFormat"] as? String,
      bindings =
        if (scheme.containsKey("x-sunday-security")) {
          GeneratedSecurityReader.binding(scheme["x-sunday-security"], "security scheme '$name'.x-sunday-security")
        } else {
          null
        },
      headers = listOfNotNull(parameter?.takeIf { it.location == GeneratedParameter.Location.HEADER }),
      queryParameters = listOfNotNull(parameter?.takeIf { it.location == GeneratedParameter.Location.QUERY }),
      cookieParameters = listOfNotNull(parameter?.takeIf { it.location == GeneratedParameter.Location.COOKIE }),
      documentation = documentation(description = scheme["description"] as? String),
      openIdConnectUrl = scheme["openIdConnectUrl"] as? String,
      oauthFlows =
        (scheme["flows"] as? Map<*, *>).orEmpty().entries.associate { (flowName, value) ->
          val flow = (value as? Map<*, *>).orEmpty()
          flowName.toString() to
            GeneratedOAuthFlow(
              authorizationUrl = flow["authorizationUrl"] as? String,
              tokenUrl = flow["tokenUrl"] as? String,
              refreshUrl = flow["refreshUrl"] as? String,
              scopes =
                (flow["scopes"] as? Map<*, *>).orEmpty().entries.associate {
                  it.key.toString() to
                    it.value.toString()
                },
            )
        },
    )
  }

  private fun OpenApiSourceDocument.headerParameter(
    nameValue: Any?,
    value: Any?,
  ): GeneratedParameter? {
    val wireName = nameValue as? String ?: return null
    val header = (value as? Map<*, *>).orEmpty()
    val generatedName = wireName.toLowerCamelCase()
    val schema = header.mapValue("schema").orEmpty()
    val effectiveSchema = resolveSchema(schema)
    return GeneratedParameter(
      name = generatedName,
      location = GeneratedParameter.Location.HEADER,
      type = schemaTypeRef(schema, generatedName.toUpperCamelCase(), null),
      required = header["required"] == true,
      serializationName = wireName.takeUnless { it == generatedName },
      encoding = GeneratedParameterEncoding(style = header["style"] as? String ?: "simple"),
      validation = validation(effectiveSchema),
      constantValue = effectiveSchema.constantValue(),
      examples = header.examples(),
      documentation = documentation(description = header["description"] as? String),
    )
  }

  private fun OpenApiSourceDocument.serviceIdentitySeed(
    path: String,
    pathService: String?,
    operation: Map<*, *>,
  ): ServiceIdentitySeed {
    val explicitService = operation.stringValue("x-sunday-service") ?: pathService
    if (explicitService != null) {
      return ServiceIdentitySeed(explicitService, GeneratedIdentity.explicit(normalizedCompositionId(explicitService)))
    }

    if (operation.streaming() != null) {
      val serviceLabel = path.trim('/').substringBefore('/').toUpperCamelCase()
      return ServiceIdentitySeed(serviceLabel, GeneratedIdentity.native(normalizedCompositionId(serviceLabel)))
    }

    val taggedService = taggedServiceLabel(operation, path)
    if (taggedService != null) {
      return ServiceIdentitySeed(
        taggedService,
        GeneratedIdentity.native(normalizedCompositionId(taggedService)),
        serviceTag = taggedService,
      )
    }

    val serviceLabel = title.removeSuffix(" API")
    return ServiceIdentitySeed(serviceLabel, GeneratedIdentity.native(normalizedCompositionId(serviceLabel)))
  }

  private fun OpenApiSourceDocument.taggedServiceLabel(
    operation: Map<*, *>,
    path: String,
  ): String? {
    val tags =
      operation
        .listValue("tags")
        .mapNotNull { tag -> (tag as? String)?.trimToNull() }
        .distinct()
    val serviceTags =
      if (options.deriveServicesFromTags) {
        tags
      } else {
        val serviceGroupTags =
          listValue("tags")
            .mapNotNull { tag -> tag as? Map<*, *> }
            .filter { tag -> tag.serviceGroup() }
            .mapNotNull { tag -> (tag["name"] as? String)?.trimToNull() }
            .toSet()
        tags.filter { tag -> tag in serviceGroupTags }
      }

    require(serviceTags.size <= 1) {
      "OpenAPI path '$path' operation has multiple service tags (${serviceTags.joinToString()}). " +
        "Add x-sunday-service to select one generated service explicitly."
    }
    return serviceTags.singleOrNull()
  }

  private fun OpenApiSourceDocument.excludedByTag(operation: Map<*, *>): Boolean {
    val tags =
      operation
        .listValue("tags")
        .mapNotNull { tag -> (tag as? String)?.trimToNull() }
        .toSet()
    if (tags.isEmpty()) {
      return false
    }
    return listValue("tags")
      .mapNotNull { tag -> tag as? Map<*, *> }
      .any { tag -> tag["name"] in tags && tag.excluded() }
  }

  private fun Map<*, *>.generatedOperationId(
    method: String,
    path: String,
  ): String =
    stringValue("x-sunday-operationId")
      ?: stringValue("operationId")
      ?: method.toLowerCamelCase() + path.toUpperCamelCase()

  private fun Map<*, *>.compositionOperationIdentity(operationId: String): GeneratedIdentity =
    stringValue("x-sunday-operationId")
      ?.let(GeneratedIdentity::explicit)
      ?: GeneratedIdentity.native(operationId)

  private fun OpenApiSourceDocument.compositionApiIdentity(): GeneratedIdentity =
    stringValue("x-sunday-apiId")
      ?.let(GeneratedIdentity::explicit)
      ?: GeneratedIdentity.native(normalizedCompositionId(title))

  private fun Map<*, *>.problemRefs(): List<GeneratedTypeRef> =
    listValue("x-sunday-problems").mapNotNull { problemName ->
      (problemName as? String)?.toUpperCamelCase()?.let { GeneratedTypeRef.named(it + "Problem") }
    }

  private fun Map<*, *>.nullify(): GeneratedNullify? {
    val values = listValue("x-sunday-nullify")
    val problems =
      values.mapNotNull { value ->
        (value as? String)
          ?.takeUnless { it.toIntOrNull() != null }
          ?.toUpperCamelCase()
          ?.let { GeneratedTypeRef.named(it + "Problem") }
      }
    val statuses = values.mapNotNull { value -> (value as? Number)?.toInt() ?: (value as? String)?.toIntOrNull() }
    return GeneratedNullify(problems = problems, statuses = statuses).takeUnless { it == GeneratedNullify() }
  }

  private fun Map<*, *>.policy(): GeneratedPolicy? =
    if (containsKey("x-sunday-policy")) {
      GeneratedPolicyReader.read(this["x-sunday-policy"], "x-sunday-policy")
    } else {
      null
    }

  private fun GeneratedPolicy?.mergeWith(overrides: GeneratedPolicy?): GeneratedPolicy? =
    when {
      this == null -> overrides
      overrides == null -> this
      else -> inherit(overrides)
    }

  private fun Map<*, *>.streaming(): GeneratedStreaming? =
    responses()
      .values
      .flatMap { response -> response.content().entries }
      .any { (mediaType, media) ->
        mediaType == "text/event-stream"
      }.takeIf { it }
      ?.let { GeneratedStreaming(kind = GeneratedStreaming.Kind.EVENT_STREAM) }

  private fun OpenApiSourceDocument.rootZanzibar(): Map<String, String> = mapValue("x-sunday-zanzibar").zanzibarMap()

  private fun OpenApiSourceDocument.rootZanzibarUserSource(): GeneratedZanzibarUserSource? =
    mapValue("x-sunday-zanzibar").zanzibarUserSource()

  private fun OpenApiSourceDocument.auth(
    operation: Map<*, *>,
    security: List<Any?>?,
    pathItem: Map<*, *>,
  ): GeneratedAuth? {
    val zanzibar = operation.mapValue("x-sunday-zanzibar")
    return auth(
      security,
      zanzibar = rootZanzibar() + zanzibar.zanzibarMap(),
      zanzibarUserSource = zanzibar.zanzibarUserSource() ?: rootZanzibarUserSource(),
      selection =
        listOfNotNull(pathItem.securitySelection(), operation.securitySelection())
          .reduceOrNull { inherited, local -> inherited.inherit(local) },
    )
  }

  private fun Map<*, *>.securitySelection(): GeneratedEnvironment<GeneratedSecuritySelection>? =
    if (containsKey(
        "x-sunday-security",
      )
    ) {
      GeneratedSecurityReader.selection(this["x-sunday-security"], "x-sunday-security")
    } else {
      null
    }

  private fun OpenApiSourceDocument.discriminatorValues(): Map<String, String> =
    schemas.values
      .flatMap { schema ->
        schema
          .mapValue("discriminator")
          ?.mapValue("mapping")
          .orEmpty()
          .mapNotNull { (value, ref) -> (ref as? String)?.substringAfterLast('/')?.let { it to value.toString() } }
      }.toMap()

  private fun OpenApiSourceDocument.resolveSchema(schema: Map<*, *>): Map<*, *> = analysis.analyze(schema).metadata

  private fun Map<*, *>.content(): Map<String, Map<*, *>> =
    mapValue("content")
      .orEmpty()
      .mapNotNull { (mediaType, media) ->
        (mediaType as? String)?.let { it to (media as? Map<*, *>).orEmpty() }
      }.toMap()

  private fun Map<*, *>.responses(): Map<String, Map<*, *>> =
    mapValue("responses")
      .orEmpty()
      .mapNotNull { (status, response) ->
        (status as? String)?.let { it to (response as? Map<*, *>).orEmpty() }
      }.toMap()

  private fun Map<*, *>.operationMethods(): List<String> =
    keys.mapNotNull { key -> (key as? String)?.takeIf(httpMethods::contains) }

  private fun List<GeneratedPayloadOption>.groupByType(): List<GeneratedPayloadOption> =
    groupBy { payload -> payload.type }
      .values
      .map { payloads ->
        payloads.first().copy(mediaTypes = payloads.flatMap { payload -> payload.mediaTypes }.distinct())
      }

  private fun Map<*, *>.encoding(location: GeneratedParameter.Location): GeneratedParameterEncoding? {
    val style =
      (this["style"] as? String)
        ?: when (location) {
          GeneratedParameter.Location.QUERY, GeneratedParameter.Location.COOKIE -> "form"
          GeneratedParameter.Location.PATH, GeneratedParameter.Location.HEADER -> "simple"
          else -> null
        }
    val explode =
      this["explode"] as? Boolean
        ?: when (location) {
          GeneratedParameter.Location.QUERY, GeneratedParameter.Location.COOKIE -> true
          GeneratedParameter.Location.PATH, GeneratedParameter.Location.HEADER -> false
          else -> null
        }
    return GeneratedParameterEncoding(
      style = style,
      explode = explode,
      allowReserved = this["allowReserved"] as? Boolean,
      allowEmptyValue = this["allowEmptyValue"] as? Boolean,
    ).takeUnless { it == GeneratedParameterEncoding() }
  }

  private fun Map<*, *>.examples(mediaType: String? = null): List<GeneratedExample> {
    val examples =
      mapValue("examples").orEmpty().mapNotNull { (name, exampleValue) ->
        val example = (exampleValue as? Map<*, *>).orEmpty()
        GeneratedExample(
          name = name as? String,
          mediaType = mediaType,
          value = example["value"],
          strict = true,
          documentation =
            documentation(
              summary = example["summary"] as? String,
              description = example["description"] as? String,
            ),
        )
      }
    val example = this["example"]
    return examples.ifEmpty {
      if (example != null) {
        listOf(GeneratedExample(mediaType = mediaType, value = example, strict = true))
      } else {
        emptyList()
      }
    }
  }

  private fun OpenApiSourceDocument.tags(): List<GeneratedTag> =
    listValue("tags").mapNotNull { value ->
      val tag = value as? Map<*, *> ?: return@mapNotNull null
      GeneratedTag(
        name = tag["name"] as? String ?: return@mapNotNull null,
        serviceGroup = tag.serviceGroup(),
        policy = tag.policy(),
        jaxrs = tag.restClientJaxrs(),
        documentation = documentation(description = tag["description"] as? String),
      )
    }

  private fun Map<*, *>.serviceGroup(): Boolean = booleanValue("x-sunday-service-group") == true

  private fun Map<*, *>.excluded(): Boolean =
    when (val value = this["x-sunday-exclude"]) {
      true -> true
      is String -> enabledForTarget(value)
      else -> false
    }

  private fun enabledForTarget(value: String?): Boolean =
    when (value?.trim()?.lowercase()) {
      null, "", "true", "all", "both" -> true
      "client" -> options.generationMode == GenerationMode.Client
      "server" -> options.generationMode == GenerationMode.Server
      else -> false
    }

  private fun Map<*, *>.modeFlag(name: String): GeneratedModeFlag? =
    when (val value = this[name]) {
      true -> GeneratedModeFlag(all = true)
      is String ->
        when (value.trim().lowercase()) {
          "" -> null
          "true", "all", "both" -> GeneratedModeFlag(all = true)
          "client" -> GeneratedModeFlag(client = true)
          "server" -> GeneratedModeFlag(server = true)
          else -> null
        }
      is Map<*, *> ->
        GeneratedModeFlag(
          all = value.booleanValue("all") ?: value.booleanValue("both"),
          client = value.booleanValue("client"),
          server = value.booleanValue("server"),
        )
      else -> null
    }?.takeUnless { flag -> flag.all != true && flag.client != true && flag.server != true }

  private fun Map<*, *>.restClientJaxrs(): GeneratedJaxrs? {
    val restClient = mapValue("x-sunday-jaxrs")?.mapValue("rest-client")?.restClient()
    return GeneratedJaxrs(restClient = restClient).takeUnless { it == GeneratedJaxrs() }
  }

  private fun Map<*, *>.operationJaxrs(): GeneratedJaxrs? {
    val jaxrs = mapValue("x-sunday-jaxrs") ?: return null
    return GeneratedJaxrs(
      context = jaxrs.contextParameters(),
      sseServerResponseMode = GeneratedSseServerResponseMode.parse(jaxrs["sse-server-response-mode"]),
    ).takeUnless { it == GeneratedJaxrs() }
  }

  private fun OpenApiSourceDocument.restClientJaxrs(): GeneratedJaxrs? = source.restClientJaxrs()

  private fun Map<*, *>.contextParameters(): List<String> =
    listValue("context")
      .flatMap(::contextParameterValues)
      .distinct()

  private fun contextParameterValues(value: Any?): List<String> =
    when (value) {
      is String -> listOf(value)
      is Map<*, *> -> contextParameterValues(value)
      else -> emptyList()
    }

  private fun contextParameterValues(value: Map<*, *>): List<String> {
    val target = value.stringValue("target")
    if (!enabledForTarget(target)) {
      return emptyList()
    }
    return listOfNotNull(
      value.stringValue("type"),
      value.stringValue("name"),
      value.stringValue("value"),
    ).take(1)
  }

  private fun Map<*, *>.restClient(): GeneratedJaxrsRestClient? =
    GeneratedJaxrsRestClient(
      configKey = stringValue("config-key") ?: stringValue("configKey"),
      oidcClient = stringValue("oidc-client") ?: stringValue("oidcClient"),
      providers = listValue("providers").mapNotNull { provider -> (provider as? String)?.trimToNull() }.distinct(),
    ).takeUnless { it == GeneratedJaxrsRestClient() }

  private fun OpenApiSourceDocument.effectiveServers(
    operation: Map<*, *>,
    pathItem: Map<*, *>,
  ): List<GeneratedServer> {
    val declaration =
      when {
        operation.containsKey("servers") -> operation["servers"]
        pathItem.containsKey("servers") -> pathItem["servers"]
        else -> source["servers"]
      }
    require(declaration == null || declaration is List<*>) { "OpenAPI servers must be an array" }
    val values = declaration.orEmpty().ifEmpty { listOf(mapOf("url" to "/")) }
    val names = mutableSetOf<String>()
    return values.map { value ->
      val server = value as? Map<*, *> ?: genError("OpenAPI server must be an object")
      val url = server["url"] as? String ?: genError("OpenAPI server requires a URL")
      val name = server["name"]?.let { it as? String ?: genError("OpenAPI server name must be a string") }
      require(
        name == null || name.isNotBlank() && names.add(name),
      ) { "OpenAPI server names must be nonblank and unique" }
      val profile =
        server["x-sunday-security-profile"]?.let {
          (it as? String)?.takeIf(String::isNotBlank) ?: genError("Server security profile must be a nonblank string")
        }
      GeneratedServer(
        name = name,
        url = url,
        variables = server.serverVariables(),
        sourceUri = resolution.serverOrigins[server] ?: resolution.retrievalUri ?: location,
        securityProfile = profile,
        documentation = documentation(description = server["description"] as? String),
      )
    }
  }

  private fun Map<*, *>.serverVariables(): List<GeneratedParameter> {
    require(
      this["variables"] == null || this["variables"] is Map<*, *>,
    ) { "OpenAPI server variables must be an object" }
    return mapValue("variables").orEmpty().map { (nameValue, value) ->
      val name = nameValue as? String ?: genError("OpenAPI server variable name must be a string")
      val variable = value as? Map<*, *> ?: genError("OpenAPI server variable '$name' must be an object")
      val default =
        variable["default"] as? String ?: genError("OpenAPI server variable '$name' requires a string default")
      val allowed =
        variable["enum"]?.let { values ->
          val entries = values as? List<*> ?: genError("OpenAPI server variable '$name' enum must be an array")
          require(entries.isNotEmpty() && entries.all { it is String } && default in entries) {
            "OpenAPI server variable '$name' enum must contain strings and include its default"
          }
          entries.toList()
        }
      GeneratedParameter(
        name = name.toLowerCamelCase(),
        location = GeneratedParameter.Location.PATH,
        type = scalar("string"),
        required = true,
        defaultValue = default,
        serializationName = name.takeUnless { it == name.toLowerCamelCase() },
        allowedValues = allowed,
        documentation = documentation(description = variable["description"] as? String),
      )
    }
  }

  private fun validation(schema: Map<*, *>): Map<String, String> =
    buildMap {
      listOf("minLength", "maxLength", "pattern", "minimum", "maximum", "multipleOf", "minItems", "maxItems")
        .forEach { key -> schema[key]?.let { put(key, it.formatConstraint()) } }
      schema["uniqueItems"]?.takeIf { it == true }?.let { put("uniqueItems", it.toString()) }
    }

  private fun Any.formatConstraint(): String =
    when (this) {
      is Double -> BigDecimal.valueOf(this).stripTrailingZeros().toPlainString()
      is Float -> BigDecimal.valueOf(toDouble()).stripTrailingZeros().toPlainString()
      else -> toString()
    }

  private fun Map<*, *>.isMapModel(): Boolean =
    schemaType() == "object" &&
      mapValue("properties").orEmpty().isEmpty() &&
      mapValue("patternProperties").orEmpty().isEmpty() &&
      (this["additionalProperties"] == true || this["additionalProperties"] is Map<*, *>)

  private fun Map<*, *>.isScalarAliasModel(): Boolean = schemaType() in setOf("string", "integer", "number", "boolean")

  private fun Map<*, *>.constantValue(): Any? =
    this["const"]
      ?: (this["enum"] as? List<*>)?.singleOrNull()

  private fun Map<*, *>.discriminatorProperty(): String? = mapValue("discriminator")?.get("propertyName") as? String

  private fun Map<*, *>?.stringMap(): Map<String, String> =
    this
      .orEmpty()
      .mapNotNull { (key, value) -> (key as? String)?.let { it to value.toString() } }
      .toMap()

  private fun Map<*, *>?.zanzibarMap(): Map<String, String> =
    this
      .orEmpty()
      .filterKeys { key -> key !in listOf("user-source", "userSource") }
      .stringMap()

  private fun Map<*, *>?.zanzibarUserSource(): GeneratedZanzibarUserSource? {
    val userSource = this?.mapValue("user-source") ?: this?.mapValue("userSource") ?: return null
    val jwt = userSource.mapValue("jwt")?.zanzibarJwtUserSource()
    return GeneratedZanzibarUserSource(jwt = jwt).takeUnless { it == GeneratedZanzibarUserSource() }
  }

  private fun Map<*, *>.zanzibarJwtUserSource(): GeneratedZanzibarJwtUserSource? {
    val claims = listMember("claims").mapNotNull { value -> value as? String }
    val principalFallback = booleanValue("principal-fallback") ?: booleanValue("principalFallback") ?: false
    return GeneratedZanzibarJwtUserSource(
      claims = claims,
      principalFallback = principalFallback,
    ).takeUnless { it == GeneratedZanzibarJwtUserSource() }
  }

  private fun Map<*, *>?.listMember(name: String): List<*> = this?.get(name) as? List<*> ?: listOf<Any?>()

  private fun Map<*, *>?.booleanValue(name: String): Boolean? = this?.get(name) as? Boolean

  private fun scalar(
    name: String,
    nullable: Boolean = false,
    format: String? = null,
  ): GeneratedTypeRef = GeneratedTypeRef.scalar(name, nullable = nullable, format = format)

  private fun documentation(
    summary: String? = null,
    description: String? = null,
  ): GeneratedDocumentation? =
    GeneratedDocumentation(summary = summary, description = description).takeUnless { it == GeneratedDocumentation() }

  private fun serviceName(apiName: String): String =
    apiName
      .removeSuffix(" API")
      .split(Regex("\\s+"))
      .joinToString("") { it.toUpperCamelCase() } + "Service"

  private fun normalizedCompositionId(value: String): String {
    val parts =
      Regex("[A-Za-z0-9]+")
        .findAll(value)
        .map { match -> match.value }
        .toList()
    if (parts.isEmpty()) return "generated"
    return parts
      .mapIndexed { index, part ->
        val lower =
          if (part.all { char -> !char.isLetter() || char.isUpperCase() }) {
            part.lowercase()
          } else {
            part.replaceFirstChar { char -> char.lowercase() }
          }
        if (index == 0) {
          lower
        } else {
          lower.replaceFirstChar { char -> char.titlecase() }
        }
      }.joinToString("")
  }

  private fun String.trimToNull(): String? = trim().takeIf { it.isNotEmpty() }

  private fun Map<*, *>.enumValueNames(
    modelName: String,
    values: List<String>,
  ): List<String> {
    if (!containsKey("x-enum-varnames")) {
      return emptyList()
    }

    val names =
      this["x-enum-varnames"] as? List<*>
        ?: throw IllegalArgumentException(
          "OpenAPI enum model '$modelName' x-enum-varnames must be a list with one entry per enum value.",
        )

    if (names.size != values.size) {
      throw IllegalArgumentException(
        "OpenAPI enum model '$modelName' x-enum-varnames has ${names.size} entries for ${values.size} enum values.",
      )
    }

    return names.mapIndexed { index, name ->
      (name as? String)
        ?.trimToNull()
        ?: throw IllegalArgumentException(
          "OpenAPI enum model '$modelName' x-enum-varnames entry ${index + 1} must be a non-blank string.",
        )
    }
  }

  private fun Map<*, *>.unknownEnumValue(
    modelName: String,
    values: List<String>,
  ): String? {
    if (!containsKey("x-unknown-value")) {
      return null
    }

    val unknownValue =
      this["x-unknown-value"] as? String
        ?: throw IllegalArgumentException(
          "OpenAPI enum model '$modelName' x-unknown-value must be a string matching an enum value.",
        )

    require(unknownValue in values) {
      "OpenAPI enum model '$modelName' x-unknown-value '$unknownValue' does not match any enum value."
    }
    return unknownValue
  }

  private fun Map<*, *>.mapValue(name: String): Map<*, *>? = this[name] as? Map<*, *>

  private fun Map<*, *>.listValue(name: String): List<Any?> = (this[name] as? List<*>) ?: emptyList()

  private fun Map<*, *>.stringValue(name: String): String? = this[name] as? String

  private data class ServiceIdentitySeed(
    val serviceLabel: String,
    val identity: GeneratedIdentity,
    val serviceTag: String? = null,
  )

  private data class OperationFragment(
    val operation: GeneratedOperation,
    val identity: GeneratedIdentity,
    val seed: ServiceIdentitySeed,
    val serviceJaxrs: GeneratedJaxrs?,
    val servers: List<GeneratedServer>,
  )

  private data class ServiceFragment(
    val service: GeneratedService,
    val identity: GeneratedIdentity,
    val operationIdentities: List<Pair<GeneratedOperationIdentityKey, GeneratedIdentity>>,
  )

  private class OpenApiSourceDocument(
    val location: String,
    val resolution: OpenApiReferenceResolution,
  ) {
    val source = resolution.document

    private fun Map<*, *>.mapValue(name: String): Map<*, *>? = this[name] as? Map<*, *>

    private fun Map<*, *>.listValue(name: String): List<Any?> = (this[name] as? List<*>) ?: emptyList()

    private fun Map<*, *>.stringValue(name: String): String? = this[name] as? String

    val info: Map<*, *> = source.mapValue("info").orEmpty()
    val title: String = info["title"] as? String ?: "API"
    val paths: Map<String, Map<*, *>> =
      source
        .mapValue("paths")
        .orEmpty()
        .mapNotNull { (path, item) ->
          (path as? String)?.let { it to (item as? Map<*, *>).orEmpty() }
        }.toMap()
    val components: Map<*, *> = source.mapValue("components").orEmpty()
    val schemas = resolution.schemas
    val analysis = resolution.analysis
    val modelNames = OpenApiModelNames(schemas.keys)
    val declarationTypes = mutableMapOf<Pair<String, String>, GeneratedTypeRef>()
    val emittingInlineModels = mutableSetOf<String>()
    val servers: List<Map<*, *>> = source.listValue("servers").mapNotNull { it as? Map<*, *> }
    val security: List<Any?>? = source.securityValue()
    val securitySchemes: Map<String, Map<*, *>> =
      components
        .mapValue("securitySchemes")
        .orEmpty()
        .mapNotNull { (name, scheme) ->
          (name as? String)?.let { it to (scheme as? Map<*, *>).orEmpty() }
        }.toMap()

    fun mapValue(name: String): Map<*, *>? = source.mapValue(name)

    fun listValue(name: String): List<Any?> = source.listValue(name)

    fun stringValue(name: String): String? = source.stringValue(name)

    companion object {

      fun read(
        location: String,
        documentLoader: OpenApiDocumentLoader,
      ): OpenApiSourceDocument =
        OpenApiSourceDocument(
          location,
          OpenApiReferenceResolver(documentLoader).resolve(URI(location)),
        )
    }
  }

  private companion object {

    val jsonMapper = ObjectMapper()

    fun Map<*, *>.securityValue(): List<Any?>? =
      if (containsKey("security")) {
        this["security"] as? List<*> ?: genError("OpenAPI security must be an array")
      } else {
        null
      }

    val httpMethods = setOf("get", "put", "post", "delete", "options", "head", "patch", "trace")
  }
}
