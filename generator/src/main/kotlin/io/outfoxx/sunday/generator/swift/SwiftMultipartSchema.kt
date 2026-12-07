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
import io.outfoxx.sunday.generator.ir.GeneratedPayload
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.emit.GeneratedApiIndex
import io.outfoxx.swiftpoet.CodeBlock
import io.outfoxx.swiftpoet.joinToCode

/** Emits the same wire-name and part representation table for clients and Hummingbird routes. */
internal fun GeneratedApiIndex.swiftMultipartSchema(
  op: GeneratedOperation,
  body: GeneratedPayload,
): CodeBlock? {
  fun String.isMultipart() = substringBefore(';').trim().equals("multipart/form-data", true)
  if (body.mediaTypes.none { it.isMultipart() }) return null

  fun unsupported(feature: String): Nothing =
    genError("Swift does not support $feature for multipart operation '${op.id}' (${op.declarationUri ?: op.path})")
  if (body.payloads.any { option -> option.mediaTypes.any { it.isMultipart() } && option.type != body.type }) {
    unsupported("different request model types")
  }
  val model = modelOrNull(body.type) ?: unsupported("non-object bodies")
  if (model.kind != GeneratedModel.Kind.OBJECT ||
    model.inherits.isNotEmpty() ||
    model.discriminator != null ||
    model.patternProperties.isNotEmpty() ||
    model.additionalProperties?.allowed == true ||
    model.additionalProperties?.type != null
  ) {
    unsupported("composed or dynamic object bodies")
  }

  fun fieldKind(type: GeneratedTypeRef): String {
    val fieldModel = modelOrNull(type)
    return when {
      fieldModel?.kind == GeneratedModel.Kind.SCALAR_ALIAS -> fieldKind(fieldModel.aliases.single())
      fieldModel?.kind == GeneratedModel.Kind.ENUM -> "text"
      type.isRawBinary -> "binary"
      type.kind != GeneratedTypeRef.Kind.SCALAR -> "json"
      type.name == "boolean" -> "boolean"
      type.name in setOf("integer", "number", "int32", "int64", "double") ||
        type.format in setOf("date", "time", "date-time") -> "number"
      type.name == "string" -> "text"
      else -> unsupported("field type ${type.name}")
    }
  }
  val fields = model.properties.associateBy { it.serializationName ?: it.name }
  if (!fields.keys.containsAll(body.multipartEncoding.keys)) unsupported("encoding for an undeclared field")
  val entries =
    fields.map { (name, property) ->
      val encoding = body.multipartEncoding[name].orEmpty()
      val customKeys = encoding.keys.filterNot { it == "contentType" || it.startsWith("x-") }
      if (customKeys.isNotEmpty()) {
        unsupported("custom part encoding for '$name'")
      }
      val media = encoding["contentType"] as? String
      if (media != null && !media.matches(Regex("""[A-Za-z0-9!#$&^_.+-]+/[A-Za-z0-9!#$&^_.+-]+"""))) {
        unsupported("non-concrete part content type '$media'")
      }
      val element =
        when {
          property.type.kind == GeneratedTypeRef.Kind.ARRAY -> property.type.arguments.single()
          else -> modelOrNull(property.type)?.takeIf { it.kind == GeneratedModel.Kind.ARRAY }?.aliases?.single()
        }
      val kind = fieldKind(element ?: property.type)
      val isJson = media?.lowercase()?.let { it == "application/json" || it.endsWith("+json") } == true
      if (kind == "json" && media != null && !isJson) unsupported("non-JSON object encoding for '$name'")
      val args = CodeBlock.builder().add(".%L", if (isJson && kind != "binary") "json" else kind)
      if (property.required && !property.readOnly) args.add(", required: true")
      if (element != null) args.add(", repeated: true")
      if (media != null) args.add(", contentType: %S", media)
      CodeBlock.of("%S: .init(%L)", name, args.build())
    }
  val dictionary = if (entries.isEmpty()) CodeBlock.of("[:]") else CodeBlock.of("[%L]", entries.joinToCode(", "))
  return CodeBlock.of(".init(%L, allowsUnknownParts: %L)", dictionary, model.closed != true)
}
