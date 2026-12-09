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

package io.outfoxx.sunday.generator.swift

import io.outfoxx.sunday.generator.GenerationMode
import io.outfoxx.sunday.generator.common.HttpStatus
import io.outfoxx.sunday.generator.genError
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedParameter
import io.outfoxx.sunday.generator.ir.GeneratedPayloadOption
import io.outfoxx.sunday.generator.ir.GeneratedResponse
import io.outfoxx.sunday.generator.ir.GeneratedSseServerResponseMode
import io.outfoxx.sunday.generator.ir.GeneratedStreaming
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.emit.GeneratedApiIndex
import io.outfoxx.sunday.generator.ir.emit.enabledFor
import io.outfoxx.sunday.generator.swift.utils.ASYNC_THROWING_STREAM
import io.outfoxx.sunday.generator.swift.utils.SENDABLE
import io.outfoxx.sunday.generator.swift.utils.swiftIdentifierName
import io.outfoxx.swiftpoet.CodeBlock
import io.outfoxx.swiftpoet.ComposedTypeName
import io.outfoxx.swiftpoet.DATA
import io.outfoxx.swiftpoet.DeclaredTypeName
import io.outfoxx.swiftpoet.Modifier.PUBLIC
import io.outfoxx.swiftpoet.NameAllocator
import io.outfoxx.swiftpoet.STRING
import io.outfoxx.swiftpoet.TupleTypeName
import io.outfoxx.swiftpoet.TypeName
import io.outfoxx.swiftpoet.TypeSpec
import io.outfoxx.swiftpoet.joinToCode
import io.outfoxx.swiftpoet.parameterizedBy

/** Generates a delegate's result type and the matching transport switch from the same response declarations. */
internal class SwiftHummingbirdResponses(
  private val operation: GeneratedOperation,
  private val index: GeneratedApiIndex,
  private val swiftType: (GeneratedTypeRef) -> TypeName,
  private val validation: (GeneratedTypeRef, String) -> CodeBlock?,
  eventVariants: (GeneratedOperation, GeneratedTypeRef) -> List<SwiftEventVariant>,
  private val sseMode: GeneratedSseServerResponseMode,
  nestedType: (String) -> DeclaredTypeName,
) {
  private val adapter = DeclaredTypeName("SundayHummingbird", "SundayHTTP")
  private val headerWriter = DeclaredTypeName("SundayHummingbird", "SundayResponseHeaders")
  private val response = DeclaredTypeName("Hummingbird", "Response")
  private val variants = operation.responses.filterNot { it.isProblem && it.headers.isEmpty() }
  private val eventResponse =
    operation.streaming?.let { streaming ->
      if (streaming.kind != GeneratedStreaming.Kind.EVENT_STREAM) {
        unsupported("streaming mode $streaming")
      }
      val successes = variants.filter { it.status in 200..299 }
      val declared = successes.filter { "text/event-stream" in it.mediaTypes }
      val event = (declared.ifEmpty { successes }).singleOrNull() ?: unsupported("ambiguous SSE response")
      if (event.status != 200) unsupported("SSE with status ${event.status}")
      if (event.type == null &&
        sseMode != GeneratedSseServerResponseMode.RAW
      ) {
        unsupported("SSE without an event schema")
      }
      event
    }

  private val events =
    if (sseMode != GeneratedSseServerResponseMode.RAW &&
      operation.streaming?.eventMode == GeneratedStreaming.EventMode.DISCRIMINATED
    ) {
      eventVariants(operation, requireNotNull(eventResponse?.type))
    } else {
      emptyList()
    }
  private val eventType = if (events.isEmpty()) null else nestedType("Event")

  private val enumName =
    if (variants.size > 1 ||
      variants.any { it.headers.isNotEmpty() || it.status !in 200..299 }
    ) {
      nestedType("Response")
    } else {
      null
    }

  init {
    val responses = operation.responses
    if (responses.map { it.status }.distinct().size != responses.size) unsupported("duplicate response status")
    responses.forEach { variant ->
      val code = variant.status ?: unsupported("response without a concrete status")
      if (code !in 200..599) unsupported("status $code")
      if (code in setOf(204, 205, 304) && variant.type != null) unsupported("body for status $code")
      if (variant.isDownload &&
        (
          variant === eventResponse ||
            code !in 200..299 ||
            !isRawOctetStream(variant.type, variant.mediaTypes, variant.payloads)
        )
      ) {
        unsupported("streaming responses other than successful raw application/octet-stream for status $code")
      }
      if (variant.payloads.any { swiftType(it.type) != variant.type?.let(swiftType) }) {
        unsupported("response representations with different types for status $code")
      }
      if (variant === eventResponse &&
        variant.mediaTypes.any { it != "text/event-stream" && it != "application/json" }
      ) {
        unsupported("response media for SSE")
      }
      if (variant !== eventResponse &&
        !variant.isProblem &&
        variant.type != null &&
        hummingbirdMedia(variant.mediaTypes, swiftType(variant.type), request = false) == null
      ) {
        unsupported("response media for status $code")
      }
      if (variant.headers
          .map { it.wireName.lowercase() }
          .distinct()
          .size != variant.headers.size
      ) {
        unsupported("duplicate response header for status $code")
      }
      variant.headers.forEach(::checkHeader)
    }
    if (variants.isEmpty()) unsupported("no delegate response")
  }

  val returnType: TypeName? get() = enumName ?: variants.singleOrNull()?.bodyType

  fun eventDeclaration(): TypeSpec? {
    val name = eventType ?: return null
    return TypeSpec
      .enumBuilder(name)
      .addModifiers(PUBLIC)
      .addSuperType(SENDABLE)
      .addDoc("Named events emitted by %L %L.\n", operation.method, operation.path)
      .apply { events.forEach { addEnumCase(it.caseName, it.typeName) } }
      .build()
  }

  fun declaration(): TypeSpec? {
    val name = enumName ?: return null
    val declaration =
      TypeSpec
        .enumBuilder(name)
        .addModifiers(PUBLIC)
        .addSuperType(SENDABLE)
        .addDoc("Declared HTTP responses for %L %L.\n", operation.method, operation.path)
    for (variant in variants) {
      val names = NameAllocator()
      val fields =
        buildList {
          variant.bodyType?.let { add(names.newName("body") to it) }
          variant.headers.forEach { header ->
            val type = swiftType(header.type)
            add(names.newName(header.name.swiftIdentifierName) to if (header.required) type else type.makeOptional())
          }
        }
      if (fields.isEmpty()) {
        declaration.addEnumCase(variant.caseName)
      } else {
        declaration.addEnumCase(variant.caseName, TupleTypeName.of(*fields.toTypedArray()))
      }
    }
    return declaration.build()
  }

  fun render(call: CodeBlock): CodeBlock {
    val code = CodeBlock.builder()
    if (enumName != null) code.add("switch %L {\n", call)
    for (variant in variants) {
      if (enumName != null) {
        val values =
          listOfNotNull(variant.bodyType?.let { "responseBody" }) + variant.headers.indices.map { "header$it" }
        if (values.isEmpty()) {
          code.add("case .%L:\n%>", variant.caseName)
        } else {
          code.add("case let .%L(%L):\n%>", variant.caseName, values.joinToString(", "))
        }
      } else if (variant.bodyType == null) {
        code.addStatement("%L", call)
      } else {
        code.addStatement("let responseBody = %L", call)
      }
      val status = status(requireNotNull(variant.status))
      val body = variant.type
      val encoded =
        when {
          variant.isDownload ->
            CodeBlock.of(
              "try responseBody.response(status: %L, for: request, mediaTypes: %L)",
              status,
              hummingbirdMedia(variant.mediaTypes, DATA, request = false),
            )
          variant === eventResponse && sseMode == GeneratedSseServerResponseMode.RAW ->
            CodeBlock.of("%T.rawResponse(responseBody, status: %L, for: request)", eventStream, status)
          body == null -> CodeBlock.of("%T(status: %L)", response, status)
          variant === eventResponse -> streamResponse(body, status)
          variant.isProblem ->
            CodeBlock.of("try %T.problem(responseBody, status: %L, for: request, context: context)", adapter, status)
          else -> {
            val check = validation(body, "response")?.let { CodeBlock.of(", validate: %L", it) } ?: CodeBlock.of("")
            CodeBlock.of(
              "try %T.response(responseBody, status: %L, for: request, context: context, mediaTypes: %L%L)",
              adapter,
              status,
              hummingbirdMedia(variant.mediaTypes, swiftType(body), request = false),
              if (body.isRawBinary) CodeBlock.of(", rawBody: true%L", check) else check,
            )
          }
        }
      if (variant.headers.isEmpty()) {
        code.add("return %L\n", encoded)
      } else {
        code.add("var response = %L\n", encoded)
        variant.headers.forEachIndexed { i, header ->
          index.swiftParameterValidation(header, "header$i", !header.required, headerWriter)?.let(code::add)
          val setter = if (header.type.kind == GeneratedTypeRef.Kind.ARRAY) "setList" else "set"
          code.addStatement("try %T.%L(%S, header%L, on: &response)", headerWriter, setter, header.wireName, i)
        }
        code.addStatement("return response")
      }
      if (enumName != null) code.unindent()
    }
    if (enumName != null) code.add("}\n")
    return code.build()
  }

  private fun streamResponse(
    body: GeneratedTypeRef,
    status: CodeBlock,
  ): CodeBlock {
    val outboundEvents = sseMode == GeneratedSseServerResponseMode.OUTBOUND_EVENT
    val method = if (outboundEvents) "outboundResponse" else "response"
    val code = CodeBlock.builder()
    code.add("%T.%L(responseBody, status: %L, for: request, context: context", eventStream, method, status)
    if (events.isEmpty()) {
      if (outboundEvents) code.add(", event: { try .init($0")
      validation(body, "response")?.let { code.add(", validate: %L", it) }
      if (outboundEvents) code.add(") }")
    } else {
      code.add(", event: { event in\n%>switch event {\n")
      for (variant in events) {
        code.add("case .%L(let value):\n%>return try .init(value, name: %S", variant.caseName, variant.wireName)
        validation(variant.type, "response")?.let { code.add(", validate: %L", it) }
        code.add(")\n%<")
      }
      code.add("}\n%<}")
    }
    return code.add(")").build()
  }

  private val GeneratedResponse.isDownload get() = streaming?.enabledFor(GenerationMode.Server) == true

  private val GeneratedResponse.bodyType: TypeName?
    get() {
      if (isDownload) return DeclaredTypeName("SundayHummingbird", "SundayDownloadBody")
      if (this !== eventResponse) return type?.let(swiftType)
      val payload =
        when (sseMode) {
          GeneratedSseServerResponseMode.RAW -> DATA
          GeneratedSseServerResponseMode.TYPED -> eventType ?: swiftType(requireNotNull(type))
          GeneratedSseServerResponseMode.OUTBOUND_EVENT ->
            eventStream.nestedType("Frame").parameterizedBy(eventType ?: swiftType(requireNotNull(type)))
        }
      return ASYNC_THROWING_STREAM.parameterizedBy(payload, ComposedTypeName.composed(".any Swift.Error"))
    }

  private fun checkHeader(header: GeneratedParameter) {
    val type = header.type
    val element = if (type.kind == GeneratedTypeRef.Kind.ARRAY) type.arguments.singleOrNull() else type
    if (!headerToken.matches(header.wireName) ||
      header.wireName.lowercase() in framingHeaders ||
      header.encoding?.style !in setOf(null, "simple") ||
      header.validation.keys.any { it !in swiftParameterFacets } ||
      type.collection != null ||
      element?.kind != GeneratedTypeRef.Kind.SCALAR ||
      element.name !in setOf("string", "integer", "int32", "int64", "number", "double", "boolean") ||
      element.format !in setOf(null, "uri", "uri-reference", "url", "uuid", "int32", "int64", "float", "double") ||
      (element !== type && element.nullable)
    ) {
      unsupported("response header '${header.wireName}'")
    }
  }

  private val GeneratedParameter.wireName get() = serializationName ?: name
  private val GeneratedResponse.caseName get() =
    HttpStatus
      .find(requireNotNull(status))
      ?.name
      ?.lowercase()
      ?.swiftIdentifierName
      ?: "status$status"

  private fun unsupported(feature: String): Nothing =
    genError(
      "Swift/Hummingbird does not support $feature for '${operation.id}' (${operation.declarationUri ?: operation.path})",
    )

  companion object {
    private val eventStream = DeclaredTypeName("SundayHummingbird", "SundayEventStream")
    private val headerToken = Regex("[!#$%&'*+.^_`|~A-Za-z0-9-]+")
    private val framingHeaders = setOf("content-length", "transfer-encoding", "connection", "trailer", "content-type")

    /** Preserves standard reason phrases and extension status codes. */
    fun status(code: Int): CodeBlock =
      HttpStatus.find(code)?.let { CodeBlock.of(".init(code: %L, reasonPhrase: %S)", code, it.text) }
        ?: CodeBlock.of(".init(code: %L)", code)
  }
}

/** Problem responses without additional fields retain the throwing delegate API. */
internal val GeneratedResponse.isProblem: Boolean
  get() = status !in 200..299 && "application/problem+json" in mediaTypes

/** Selects codecs that can represent the delegate type before emitting any routes. */
internal fun hummingbirdMedia(
  mediaTypes: List<String>,
  type: TypeName,
  request: Boolean,
): CodeBlock? {
  val media = mediaTypes.ifEmpty { listOf("application/json") }
  for (entry in media) {
    val essence = entry.substringBefore(';').trim().lowercase()
    val structured =
      essence in setOf("application/json", "application/cbor", "application/x-www-form-urlencoded") ||
        essence.endsWith("+json") ||
        (request && essence == "multipart/form-data")
    val plainText =
      !request &&
        type == STRING &&
        essence == "text/plain" &&
        entry.split(';').drop(1).none { parameter ->
          parameter.substringBefore('=').trim().equals("charset", true) &&
            !parameter
              .substringAfter('=')
              .trim()
              .trim('"')
              .equals("utf-8", true)
        }
    if (!structured && !plainText && (type != DATA || (!request && '*' in essence))) return null
  }
  return CodeBlock.of("[%L]", media.map { CodeBlock.of("%S", it) }.joinToCode(", "))
}

internal val GeneratedTypeRef.isRawBinary: Boolean get() =
  kind == GeneratedTypeRef.Kind.SCALAR &&
    (format == "binary" || name == "file")

/** A streaming binary binding must support every declared representation. */
internal fun isRawOctetStream(
  type: GeneratedTypeRef?,
  mediaTypes: List<String>,
  payloads: List<GeneratedPayloadOption>,
): Boolean =
  type?.isRawBinary == true &&
    mediaTypes.isNotEmpty() &&
    payloads.all { it.type.isRawBinary } &&
    (mediaTypes + payloads.flatMap { it.mediaTypes }).all {
      it.substringBefore(';').trim().equals("application/octet-stream", ignoreCase = true)
    }
