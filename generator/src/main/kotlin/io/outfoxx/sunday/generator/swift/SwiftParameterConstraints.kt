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

import io.outfoxx.sunday.generator.ir.GeneratedModel
import io.outfoxx.sunday.generator.ir.GeneratedModelProperty
import io.outfoxx.sunday.generator.ir.GeneratedParameter
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.emit.GeneratedApiIndex
import io.outfoxx.sunday.generator.swift.utils.SwiftModelRuntime
import io.outfoxx.swiftpoet.CodeBlock
import io.outfoxx.swiftpoet.DeclaredTypeName

internal val swiftParameterFacets =
  setOf(
    "minimum",
    "maximum",
    "exclusiveMinimum",
    "exclusiveMaximum",
    "multipleOf",
    "pattern",
    "minLength",
    "maxLength",
    "minItems",
    "maxItems",
    "uniqueItems",
  )

/** Renders shared model constraints against a bound argument or typed response header. */
internal fun GeneratedApiIndex.swiftParameterValidation(
  parameter: GeneratedParameter,
  variable: String,
  optional: Boolean,
  adapter: DeclaredTypeName,
): CodeBlock? {
  val allowed = parameter.constantValue?.let { listOf(it) } ?: parameter.allowedValues
  if (parameter.validation.isEmpty() && allowed == null) return null
  val model = SwiftModelRuntime("SundayCore")
  val type = parameter.type
  val element = type.arguments.singleOrNull()
  val value = if (optional) "value" else variable

  fun projection(
    type: GeneratedTypeRef,
    value: String,
  ): CodeBlock =
    when {
      modelOrNull(type)?.kind == GeneratedModel.Kind.ENUM -> CodeBlock.of(".string(%L.rawValue)", value)
      type.format in setOf("uri", "uri-reference", "url") -> CodeBlock.of(".string(%L.absoluteString)", value)
      type.format == "uuid" -> CodeBlock.of(".string(%L.uuidString)", value)
      type.name == "string" -> CodeBlock.of(".string(%L)", value)
      type.name == "boolean" -> CodeBlock.of(".boolean(%L)", value)
      else -> CodeBlock.of(".number(String(describing: %L))", value)
    }
  val projected =
    if (element == null) {
      projection(type, value)
    } else {
      CodeBlock.of(".array { %L.map { %L } }", value, projection(element, "$0"))
    }
  val property =
    GeneratedModelProperty(parameter.name, type, validation = parameter.validation, allowedValues = allowed)
  val constraints = model.valueConstraints.metadata(property, element)
  return CodeBlock
    .builder()
    .apply {
      if (optional) add("if let value = %L {\n%>", variable)
      addStatement(
        "try %T.validate(%L, field: %S, constraints: %L)",
        adapter,
        projected,
        parameter.serializationName ?: parameter.name,
        constraints,
      )
      if (optional) add("%<}\n")
    }.build()
}
