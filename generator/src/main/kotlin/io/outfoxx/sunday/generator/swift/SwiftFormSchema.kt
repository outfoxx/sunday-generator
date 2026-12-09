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

import io.outfoxx.sunday.generator.genError
import io.outfoxx.sunday.generator.ir.GeneratedModel
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.emit.GeneratedApiIndex
import io.outfoxx.swiftpoet.CodeBlock
import io.outfoxx.swiftpoet.joinToCode

/** Emits the scalar conversions shared by form request, response and deep-object query decoders. */
internal fun GeneratedApiIndex.swiftFormSchema(
  op: GeneratedOperation,
  type: GeneratedTypeRef,
  parents: Set<GeneratedModel> = emptySet(),
): CodeBlock {
  fun unsupported(feature: String): Nothing =
    genError("Swift does not support $feature for '${op.id}' (${op.declarationUri ?: op.path})")
  val model = modelOrNull(type)
  if (model != null && model in parents) unsupported("recursive form schema ${model.name}")
  return when {
    model?.kind == GeneratedModel.Kind.ENUM -> CodeBlock.of(".string")
    model?.kind == GeneratedModel.Kind.SCALAR_ALIAS -> swiftFormSchema(op, model.aliases.single(), parents + model)
    model?.kind == GeneratedModel.Kind.OBJECT && model.inherits.isEmpty() && model.discriminator == null -> {
      val fields =
        model.properties.map {
          CodeBlock.of("%S: %L", it.serializationName ?: it.name, swiftFormSchema(op, it.type, parents + model))
        }
      if (fields.isEmpty()) CodeBlock.of(".object([:])") else CodeBlock.of(".object([%L])", fields.joinToCode(", "))
    }
    type.kind == GeneratedTypeRef.Kind.ARRAY ->
      CodeBlock.of(
        ".array(%L)",
        swiftFormSchema(op, type.arguments.single(), parents),
      )
    type.kind == GeneratedTypeRef.Kind.MAP ->
      CodeBlock.of(
        ".dictionary(%L)",
        swiftFormSchema(op, type.arguments.last(), parents),
      )
    type.kind != GeneratedTypeRef.Kind.SCALAR -> unsupported("form field ${type.name}")
    type.name == "boolean" -> CodeBlock.of(".boolean")
    type.name in setOf("number", "integer", "int32", "int64", "double") ||
      type.format in setOf("date-time", "date", "time") -> CodeBlock.of(".number")
    type.name == "string" -> CodeBlock.of(".string")
    else -> unsupported("form field ${type.name}")
  }
}
