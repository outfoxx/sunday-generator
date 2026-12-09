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

import io.outfoxx.sunday.generator.ir.GeneratedApi
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedParameter
import io.outfoxx.sunday.generator.ir.GeneratedService
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.allowsHttpSubscriptions

internal fun GeneratedApi.pythonHttpServices(): List<GeneratedService> =
  services.mapNotNull { service ->
    service
      .copy(operations = service.operations.filter { operation -> operation.isPythonHttpOperation(service) })
      .takeIf { filtered -> filtered.operations.isNotEmpty() }
  }

private fun GeneratedOperation.isPythonHttpOperation(service: GeneratedService): Boolean =
  method.uppercase() !in asyncApiOperationMethods ||
    (path.startsWith("/") && !hasNonHttpProtocolBinding() && service.allowsHttpSubscriptions())

private fun GeneratedOperation.hasNonHttpProtocolBinding(): Boolean =
  protocol
    ?.bindings
    .orEmpty()
    .any { binding -> !binding.protocol.isHttpProtocol() }

private fun String.isHttpProtocol(): Boolean = equals("http", ignoreCase = true) || equals("https", ignoreCase = true)

private val asyncApiOperationMethods = setOf("PUBLISH", "SUBSCRIBE")

/** Structured values, named types, and native or formatted scalars need validated typed defaults. */
internal fun GeneratedParameter.hasTypedDefault(): Boolean =
  defaultValue != null &&
    (
      hasMutableDefault() ||
        type.kind != GeneratedTypeRef.Kind.SCALAR ||
        !type.format.isNullOrBlank() ||
        type.name in setOf("date", "time", "datetime", "datetime-only")
    )

/** JSON objects and arrays need independent defaults, including when their schema is unconstrained. */
internal fun GeneratedParameter.hasMutableDefault(): Boolean = defaultValue is List<*> || defaultValue is Map<*, *>
