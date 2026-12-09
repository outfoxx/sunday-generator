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

import io.outfoxx.sunday.generator.GenerationException
import io.outfoxx.sunday.generator.GenerationMode
import io.outfoxx.sunday.generator.ir.GeneratedApi
import io.outfoxx.sunday.generator.ir.GeneratedApiIrExporter
import io.outfoxx.sunday.generator.ir.GeneratedApiIrOptions
import io.outfoxx.sunday.generator.ir.GeneratedAuth
import io.outfoxx.sunday.generator.ir.GeneratedExceptionRef
import io.outfoxx.sunday.generator.ir.GeneratedHttpStatusRange
import io.outfoxx.sunday.generator.ir.GeneratedModeFlag
import io.outfoxx.sunday.generator.ir.GeneratedModel
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedParameter
import io.outfoxx.sunday.generator.ir.GeneratedPayload
import io.outfoxx.sunday.generator.ir.GeneratedPayloadOption
import io.outfoxx.sunday.generator.ir.GeneratedPolicy
import io.outfoxx.sunday.generator.ir.GeneratedPolicyDuration
import io.outfoxx.sunday.generator.ir.GeneratedPolicySetting
import io.outfoxx.sunday.generator.ir.GeneratedPolicyValues
import io.outfoxx.sunday.generator.ir.GeneratedProtocol
import io.outfoxx.sunday.generator.ir.GeneratedProtocolBinding
import io.outfoxx.sunday.generator.ir.GeneratedResponse
import io.outfoxx.sunday.generator.ir.GeneratedSecurityRequirement
import io.outfoxx.sunday.generator.ir.GeneratedSecurityScheme
import io.outfoxx.sunday.generator.ir.GeneratedServer
import io.outfoxx.sunday.generator.ir.GeneratedService
import io.outfoxx.sunday.generator.ir.GeneratedSourceSpec
import io.outfoxx.sunday.generator.ir.GeneratedSseServerResponseMode
import io.outfoxx.sunday.generator.ir.GeneratedStreaming
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@SwiftTest
class SwiftHummingbirdGenerationTest {
  private val operation = GeneratedOperation("getOrder", "GET", "/order", responses = listOf(GeneratedResponse(204)))

  @Test
  fun `all four server policies compose`() {
    val supported =
      GeneratedPolicyValues(
        timeout = GeneratedPolicySetting(value = GeneratedPolicyDuration(1, 2)),
        rateLimit = GeneratedPolicySetting(value = GeneratedPolicyValues.RateLimit(value = 2)),
        retry = GeneratedPolicySetting(value = GeneratedPolicyValues.Retry(maxRetries = 1)),
      )
    generate(operation.copy(policy = GeneratedPolicy(server = supported)))
    val breaker = GeneratedPolicySetting(value = GeneratedPolicyValues.CircuitBreaker())
    generate(operation.copy(policy = GeneratedPolicy(server = supported.copy(circuitBreaker = breaker))))
  }

  @Test
  fun `rate limiting requires capacity and a positive window after policy resolution`() {
    for (rate in listOf(
      GeneratedPolicyValues.RateLimit(),
      GeneratedPolicyValues.RateLimit(value = 2, window = GeneratedPolicyDuration()),
    )) {
      val policy = GeneratedPolicy(server = GeneratedPolicyValues(rateLimit = GeneratedPolicySetting(value = rate)))
      val failure = assertThrows(GenerationException::class.java) { generate(operation.copy(policy = policy)) }
      assertTrue(failure.message.orEmpty().contains("rateLimit") && failure.message.orEmpty().contains("getOrder"))
    }
  }

  @Test
  fun `rejects unclassifiable retry selectors with an operation diagnostic`() {
    for ((selector, diagnostic) in listOf(
      GeneratedExceptionRef(className = "java.io.IOException") to "java.io.IOException",
      GeneratedExceptionRef(status = GeneratedHttpStatusRange(500, 599)) to "HTTP status",
      GeneratedExceptionRef(problem = "absent") to "absent",
    )) {
      val values =
        GeneratedPolicyValues(
          retry = GeneratedPolicySetting(value = GeneratedPolicyValues.Retry(retryOn = listOf(selector))),
        )
      val failure =
        assertThrows(GenerationException::class.java) {
          generate(operation.copy(policy = GeneratedPolicy(server = values)))
        }
      assertTrue(failure.message.orEmpty().contains(diagnostic) && failure.message.orEmpty().contains("getOrder"))
    }
  }

  @Test
  fun `breaker selectors reject client status ranges and unmapped exceptions`() {
    val policies =
      listOf(
        GeneratedPolicyValues.CircuitBreaker(
          failOn = listOf(GeneratedExceptionRef(status = GeneratedHttpStatusRange(500, 599))),
        ),
        GeneratedPolicyValues.CircuitBreaker(skipOn = listOf(GeneratedExceptionRef(className = "java.io.IOException"))),
      )
    for (breaker in policies) {
      val values = GeneratedPolicyValues(circuitBreaker = GeneratedPolicySetting(value = breaker))
      val failure =
        assertThrows(GenerationException::class.java) {
          generate(operation.copy(policy = GeneratedPolicy(server = values)))
        }
      assertTrue(failure.message.orEmpty().contains("circuitBreaker") && failure.message.orEmpty().contains("getOrder"))
    }
  }

  @Test
  fun `rejects inherited security before emitting a public route`() {
    val error =
      assertThrows(GenerationException::class.java) {
        generate(operation.copy(auth = GeneratedAuth()), GeneratedAuth(schemes = listOf("bearer")))
      }
    assertTrue(error.message.orEmpty().contains("Undefined security scheme 'bearer' on getOrder"))
  }

  @Test
  fun `inherited bearer requirements and explicit public overrides are supported`() {
    val bearer = GeneratedSecurityScheme("orders", type = "http", scheme = "bearer")
    val requirement = GeneratedSecurityRequirement(listOf("orders"), mapOf("orders" to listOf("orders:read")))
    val auth = GeneratedAuth(requirements = listOf(requirement), securitySchemes = listOf(bearer))
    generate(operation, auth)
    generate(operation.copy(auth = GeneratedAuth(securityOverride = true)), auth)
  }

  @Test
  fun `ordered alternatives and combined schemes are supported and malformed relations fail generation`() {
    val bearer = GeneratedSecurityScheme("orders", type = "http", scheme = "bearer")
    val basic = GeneratedSecurityScheme("password", type = "http", scheme = "basic")
    val read = GeneratedSecurityRequirement(listOf("orders"))
    val password = GeneratedSecurityRequirement(listOf("password"))
    val auth = GeneratedAuth(requirements = listOf(read), securitySchemes = listOf(bearer, basic))
    for (supported in listOf(
      auth.copy(requirements = listOf(read, password)),
      auth.copy(requirements = listOf(GeneratedSecurityRequirement(listOf("orders", "password")))),
      auth.copy(requirements = listOf(password)),
    )) {
      generate(operation, supported)
    }
    assertThrows(GenerationException::class.java) {
      generate(operation, auth.copy(zanzibar = mapOf("relation" to "reader")))
    }
  }

  @Test
  fun `HTTP servers sharing a route must agree on its authentication`() {
    val secured =
      GeneratedAuth(
        schemes = listOf("token"),
        securitySchemes = listOf(GeneratedSecurityScheme("token", type = "http", scheme = "bearer")),
      )
    val public = GeneratedAuth(securityOverride = true)
    val first = GeneratedServer("first", "https://one.example", "https")
    val second = GeneratedServer("second", "https://two.example", "https")
    val scoped = operation.copy(serverAuth = mapOf("first" to secured, "second" to public))
    val error = assertThrows(GenerationException::class.java) { generate(scoped, servers = listOf(first, second)) }
    assertTrue(error.message.orEmpty().contains("HTTP server security policy for 'getOrder'"))
    generate(scoped, servers = listOf(first, second.copy(protocol = "mqtt")))
    generate(scoped.copy(serverAuth = scoped.serverAuth + ("second" to secured)), servers = listOf(first, second))
    val partial = operation.copy(serverAuth = mapOf("first" to public))
    assertThrows(GenerationException::class.java) {
      generate(partial.copy(auth = secured), servers = listOf(first, second))
    }
    assertThrows(GenerationException::class.java) {
      generate(partial, auth = secured, servers = listOf(first, second))
    }
    generate(partial.copy(serverAuth = mapOf("first" to secured)), auth = secured, servers = listOf(first, second))
    generate(partial, auth = secured, servers = listOf(first, second.copy(protocol = "mqtt")))
  }

  @Test
  fun `rejects a non-Problem declared under the Problem media type`() {
    val error = GeneratedResponse(404, GeneratedTypeRef.scalar("string"), listOf("application/problem+json"))
    val failure =
      assertThrows(GenerationException::class.java) {
        generate(operation.copy(responses = operation.responses + error))
      }
    assertTrue(failure.message.orEmpty().contains("non-concrete Problem response for 'getOrder'"))
  }

  @Test
  fun `rejects a body for a no-content status`() {
    val response = GeneratedResponse(204, GeneratedTypeRef.scalar("string"))
    val error = assertThrows(GenerationException::class.java) { generate(operation.copy(responses = listOf(response))) }
    assertTrue(error.message.orEmpty().contains("body for status 204"))
  }

  @Test
  fun `rejects response headers that would overwrite transport framing`() {
    val type = GeneratedTypeRef.scalar("integer")
    val header = GeneratedParameter("Content-Length", GeneratedParameter.Location.HEADER, type)
    val response = GeneratedResponse(200, headers = listOf(header))
    val error = assertThrows(GenerationException::class.java) { generate(operation.copy(responses = listOf(response))) }
    assertTrue(error.message.orEmpty().contains("response header 'Content-Length'"))
  }

  @Test
  fun `streaming download requires a successful binary representation`() {
    val binary = GeneratedTypeRef.scalar("string", format = "binary")
    val raw =
      GeneratedResponse(200, binary, listOf("application/octet-stream"), streaming = GeneratedModeFlag(all = true))
    for (variant in listOf(
      raw.copy(status = 500),
      raw.copy(type = GeneratedTypeRef.scalar("integer")),
      raw.copy(mediaTypes = listOf("application/octet-stream", "application/json")),
    )) {
      val error =
        assertThrows(GenerationException::class.java) { generate(operation.copy(responses = listOf(variant))) }
      assertTrue(
        error.message.orEmpty().contains("streaming responses other than successful raw application/octet-stream"),
      )
    }
  }

  @Test
  fun `structured and mixed media bodies cannot be streamed to the delegate`() {
    val binary = GeneratedTypeRef.scalar("string", format = "binary")
    val text = GeneratedTypeRef.scalar("string")
    for (body in listOf(
      GeneratedPayload(text, listOf("application/octet-stream")),
      GeneratedPayload(binary, listOf("application/octet-stream", "application/json")),
    )) {
      val error =
        assertThrows(GenerationException::class.java) {
          generate(operation.copy(requestBody = body.copy(streaming = GeneratedModeFlag(server = true))))
        }
      assertTrue(error.message.orEmpty().contains("streaming request bodies other than raw application/octet-stream"))
    }
    val clientOnly = GeneratedPayload(text, listOf("application/json"), streaming = GeneratedModeFlag(client = true))
    generate(operation.copy(requestBody = clientOnly))
  }

  @Test
  fun `rejects incompatible negotiated request schemas before emitting the route`() {
    val integer = GeneratedTypeRef.scalar("integer")
    val text = GeneratedTypeRef.scalar("string")
    val payload =
      GeneratedPayload(
        integer,
        listOf("application/json", "application/cbor"),
        listOf(
          GeneratedPayloadOption(integer, listOf("application/json")),
          GeneratedPayloadOption(text, listOf("application/cbor")),
        ),
      )
    val error = assertThrows(GenerationException::class.java) { generate(operation.copy(requestBody = payload)) }
    assertTrue(error.message.orEmpty().contains("request representations with different types for 'getOrder'"))
  }

  @Test
  fun `an HTTP subscription defaults the handshake status only for SSE GET`() {
    val stream =
      operation.copy(
        method = "SUBSCRIBE",
        streaming = GeneratedStreaming(GeneratedStreaming.Kind.EVENT_STREAM),
        responses = listOf(GeneratedResponse(type = GeneratedTypeRef.scalar("string"))),
      )
    generate(stream)
    val binding = GeneratedProtocolBinding(GeneratedProtocolBinding.Kind.OPERATION, "http", mapOf("method" to "POST"))
    val error =
      assertThrows(GenerationException::class.java) {
        generate(stream.copy(protocol = GeneratedProtocol(bindings = listOf(binding))))
      }
    assertTrue(error.message.orEmpty().contains("SSE over HTTP POST"))
    assertThrows(GenerationException::class.java) { generate(stream.copy(method = "GET")) }
  }

  @Test
  fun `requires an element schema for typed SSE`() {
    val stream = GeneratedStreaming(GeneratedStreaming.Kind.EVENT_STREAM)
    val response = GeneratedResponse(200, mediaTypes = listOf("text/event-stream"))
    val failure =
      assertThrows(GenerationException::class.java) {
        generate(operation.copy(streaming = stream, responses = listOf(response)))
      }
    assertTrue(failure.message.orEmpty().contains("SSE without an event schema"))
  }

  @Test
  fun `raw SSE accepts a preframed body without an element schema`() {
    val stream = GeneratedStreaming(GeneratedStreaming.Kind.EVENT_STREAM)
    val response = GeneratedResponse(200, mediaTypes = listOf("text/event-stream"))
    generate(
      operation.copy(streaming = stream, responses = listOf(response)),
      sseMode = GeneratedSseServerResponseMode.RAW,
    )
  }

  @Test
  fun `rejects duplicate event names before emitting ambiguous dispatch`() {
    val source = GeneratedSourceSpec(GeneratedSourceSpec.Kind.RAML, "memory")
    val models =
      listOf("First", "Second").map {
        GeneratedModel(it, GeneratedModel.Kind.OBJECT, source, discriminatorValue = "update")
      }
    val members = models.map { GeneratedTypeRef.named(it.name) }
    val type = GeneratedTypeRef(GeneratedTypeRef.Kind.UNION, "union", arguments = members)
    val stream = GeneratedStreaming(GeneratedStreaming.Kind.EVENT_STREAM, GeneratedStreaming.EventMode.DISCRIMINATED)
    val response = GeneratedResponse(200, type, listOf("text/event-stream"))
    val failure =
      assertThrows(GenerationException::class.java) {
        generate(operation.copy(streaming = stream, responses = listOf(response)), models = models)
      }
    assertTrue(failure.message.orEmpty().contains("Duplicate SSE event name 'update'"))
  }

  @Test
  fun `rejects unsupported multipart encodings with an operation diagnostic`() {
    val contract = requireNotNull(javaClass.getResource("/server-adapters/behavior/forms.yaml"))
    val api =
      GeneratedApiIrExporter(
        GeneratedApiIrOptions(generationMode = GenerationMode.Server),
      ).export(listOf(contract.toURI()))
    val upload = api.services.flatMap { it.operations }.single { it.id == "submitParts" }
    val body = requireNotNull(upload.requestBody)
    val invalid =
      listOf(
        mapOf("unknown" to mapOf("contentType" to "text/plain")) to "undeclared field",
        mapOf("file" to mapOf("style" to "form")) to "custom part encoding",
        mapOf("file" to mapOf("contentType" to "image/*")) to "non-concrete part content type",
        mapOf("details" to mapOf("contentType" to "text/plain")) to "non-JSON object encoding",
      )
    for ((encoding, diagnostic) in invalid) {
      val failure =
        assertThrows(GenerationException::class.java) {
          generate(upload.copy(requestBody = body.copy(multipartEncoding = encoding)), models = api.models)
        }
      assertTrue(failure.message.orEmpty().contains(diagnostic), failure.message)
      assertTrue(failure.message.orEmpty().contains(upload.id), failure.message)
    }
  }

  private fun generate(
    operation: GeneratedOperation,
    auth: GeneratedAuth? = null,
    models: List<GeneratedModel> = emptyList(),
    servers: List<GeneratedServer> = emptyList(),
    sseMode: GeneratedSseServerResponseMode = GeneratedSseServerResponseMode.TYPED,
  ) {
    val api =
      GeneratedApi(
        name = "Orders",
        source = GeneratedSourceSpec(GeneratedSourceSpec.Kind.OPENAPI, "memory"),
        services = listOf(GeneratedService("OrdersService", operations = listOf(operation), servers = servers)),
        auth = auth,
        models = models,
      )
    SwiftSundayIrGenerator(
      api,
      SwiftTypeRegistry(emptySet()),
      SwiftSundayOptions(
        "https://example.org",
        emptyList(),
        "API",
        useSundayCore = true,
        sseServerResponseMode = sseMode,
      ),
      GenerationMode.Server,
    ).generateServiceTypes()
  }
}
