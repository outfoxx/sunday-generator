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
import io.outfoxx.sunday.generator.genError
import io.outfoxx.sunday.generator.ir.GeneratedApi
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedSecurityScheme
import io.outfoxx.sunday.generator.ir.GeneratedService
import io.outfoxx.sunday.generator.ir.emit.effectiveAuth
import io.outfoxx.sunday.generator.ir.emit.endpointSecurityPolicy
import io.outfoxx.swiftpoet.CodeBlock
import io.outfoxx.swiftpoet.joinToCode

/** Lowers resolved server providers, ordered wire requirements and independent relationship checks. */
internal class SwiftHummingbirdSecurity(
  private val api: GeneratedApi,
  private val context: GenerationContext,
) {
  fun policy(
    service: GeneratedService,
    op: GeneratedOperation,
  ): CodeBlock? {
    if (op.serverAuth.isEmpty()) return renderPolicy(service, op)

    // One router handles each path, so it can only enforce a single policy across HTTP servers.
    val effective = api.effectiveAuth(service, op)
    val servers =
      service.servers.ifEmpty { api.servers }.filter {
        it.protocol?.lowercase() in
          setOf(null, "http", "https")
      }
    val policies =
      servers
        .filter { it.name in op.serverAuth }
        .map { server ->
          val selected = op.serverAuth.getValue(requireNotNull(server.name))
          val auth =
            selected.copy(
              zanzibar = selected.zanzibar.ifEmpty { effective?.zanzibar.orEmpty() },
              zanzibarUserSource = selected.zanzibarUserSource ?: effective?.zanzibarUserSource,
              selection = selected.selection ?: effective?.selection,
            )
          renderPolicy(service, op.copy(auth = auth))
        }.distinct()
    if (policies.size != 1) {
      genError("Cannot select an unambiguous HTTP server security policy for '${op.id}'")
    }
    return policies.single()
  }

  private fun renderPolicy(
    service: GeneratedService,
    op: GeneratedOperation,
  ): CodeBlock? {
    val auth = api.effectiveAuth(service, op)
    val policy = api.endpointSecurityPolicy(service, op, context)
    val alternatives =
      policy
        ?.requirements
        ?.map { requirement ->
          val members =
            requirement.schemes.map { name ->
              val scheme = policy.schemes.getValue(name)
              CodeBlock.of(
                ".init(%S, provider: %S, mechanism: %L, permissions: [%L])",
                name,
                policy.providers.getValue(name),
                mechanism(scheme),
                strings(requirement.permissions[name].orEmpty()),
              )
            }
          CodeBlock.of("[%L]", members.joinToCode(", "))
        }.orEmpty()
    val zanzibar = auth?.zanzibar.orEmpty()
    val jwt = auth?.zanzibarUserSource?.jwt
    val relation =
      if (zanzibar.isEmpty() || zanzibar["ignore"] == "true" || zanzibar["ignored"] == "true") {
        null
      } else {
        fun value(vararg names: String) = names.firstNotNullOfOrNull { zanzibar[it]?.takeIf(String::isNotBlank) }

        fun missing(key: String): Nothing = genError("Zanzibar on '${op.id}' requires $key")
        val relation = value("relation", "permission") ?: missing("a relation")
        val type = value("objectType", "resourceType") ?: missing("an object type")
        val source =
          listOfNotNull(
            value("objectId", "resourceId")?.let { CodeBlock.of(".fixed(%S)", it) },
            value("pathParam", "pathParameter", "objectIdPathParam", "resourceIdPathParam", "param")?.let {
              CodeBlock.of(".path(%S)", it)
            },
            value("queryParam", "queryParameter", "objectIdQueryParam", "resourceIdQueryParam")?.let {
              CodeBlock.of(".query(%S)", it)
            },
            value(
              "header",
              "headerName",
              "objectIdHeader",
              "resourceIdHeader",
            )?.let { CodeBlock.of(".header(%S)", it) },
            value("requestProperty", "property", "objectIdRequestProperty", "resourceIdRequestProperty")?.let {
              CodeBlock.of(".property(%S)", it)
            },
          ).singleOrNull() ?: missing("one object identifier source")
        CodeBlock.of(
          ", relationship: .init(userType: %S, objectType: %S, source: %L, relation: %S, claims: [%L], principalFallback: %L)",
          value("userType") ?: "user",
          type,
          source,
          if (relation.equals("any", true)) "*" else relation,
          strings(jwt?.claims.orEmpty()),
          jwt?.principalFallback ?: true,
        )
      }
    if (alternatives.isEmpty() && relation == null) return null
    return CodeBlock.of("[%L]%L", alternatives.joinToCode(", "), relation ?: CodeBlock.of(""))
  }

  private fun mechanism(scheme: GeneratedSecurityScheme): CodeBlock =
    when (scheme.type) {
      "oauth2", "openIdConnect" -> CodeBlock.of(".bearer")
      "mutualTLS" -> CodeBlock.of(".mutualTLS")
      "http" ->
        when (scheme.scheme?.lowercase()) {
          "bearer" -> CodeBlock.of(".bearer")
          "basic" -> CodeBlock.of(".basic")
          else -> genError("Unsupported Hummingbird HTTP authentication scheme '${scheme.scheme}'")
        }
      "apiKey" -> {
        val field = (scheme.headers + scheme.cookieParameters + scheme.queryParameters).single()
        CodeBlock.of(".%L(%S)", field.location.name.lowercase(), field.serializationName ?: field.name)
      }
      else -> genError("Unsupported Hummingbird security scheme '${scheme.name}'")
    }

  private fun strings(values: List<String>): CodeBlock = values.map { CodeBlock.of("%S", it) }.joinToCode(", ")
}
