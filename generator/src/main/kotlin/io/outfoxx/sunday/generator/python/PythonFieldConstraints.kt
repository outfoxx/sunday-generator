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

import io.outfoxx.sunday.generator.genError
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.ir.emit.GeneratedModelProperties
import java.math.BigDecimal
import java.math.BigInteger

internal fun GeneratedModelProperties.renderValidatedType(
  baseType: PythonCodeBlock,
  validation: Map<String, String>,
  context: String,
  type: GeneratedTypeRef,
): PythonCodeBlock {
  val constraints = renderFieldConstraints(validation, context, type)
  return if (constraints.isEmpty()) {
    baseType
  } else {
    PythonCodeBlock.of(
      "%T[%C, %T(%C)]",
      PythonSymbol("typing", "Annotated"),
      baseType,
      PythonSymbol("pydantic", "Field"),
      PythonCodeBlock.join(constraints, separator = ", "),
    )
  }
}

internal fun GeneratedModelProperties.renderFieldConstraints(
  validation: Map<String, String>,
  context: String,
  type: GeneratedTypeRef,
  validatesUniqueList: Boolean = false,
): List<PythonCodeBlock> =
  validation.entries.sortedBy { entry -> entry.key }.mapNotNull { (name, value) ->
    when (name) {
      "minimum" ->
        PythonCodeBlock.of(
          if (validation["exclusiveMinimum"] == "true") "gt=%L" else "ge=%L",
          value.pythonNumberLiteral("constraint '$name' on $context"),
        )
      "maximum" ->
        PythonCodeBlock.of(
          if (validation["exclusiveMaximum"] == "true") "lt=%L" else "le=%L",
          value.pythonNumberLiteral("constraint '$name' on $context"),
        )
      "exclusiveMinimum" ->
        value.renderExclusiveConstraint("gt", "minimum", name, context, validation)
      "exclusiveMaximum" ->
        value.renderExclusiveConstraint("lt", "maximum", name, context, validation)
      "multipleOf" ->
        PythonCodeBlock.of(
          "multiple_of=%L",
          value.pythonPositiveNumberLiteral("constraint '$name' on $context"),
        )
      "minLength", "minItems", "minProperties" ->
        PythonCodeBlock.of(
          "min_length=%L",
          value.pythonNonNegativeIntegerLiteral("constraint '$name' on $context"),
        )
      "maxLength", "maxItems", "maxProperties" ->
        PythonCodeBlock.of(
          "max_length=%L",
          value.pythonNonNegativeIntegerLiteral("constraint '$name' on $context"),
        )
      "pattern" ->
        if (value.containsLookaround()) {
          // A compiled pattern selects Python's re engine on both model fields and standalone adapters.
          PythonCodeBlock.of("pattern=%T(%S)", PythonSymbol("re", "compile", "_compile_regex"), value)
        } else {
          PythonCodeBlock.of("pattern=%S", value)
        }
      "uniqueItems" -> {
        when (value) {
          "true" ->
            if (!validatesUniqueList &&
              declarationType(type).let {
                it.kind == GeneratedTypeRef.Kind.ARRAY &&
                  it.collection?.name != "SET"
              }
            ) {
              genError("Python $context requires uniqueItems but is not represented as a set")
            }
          "false" -> Unit
          else -> genError("Invalid boolean constraint 'uniqueItems' value '$value' on $context")
        }
        null
      }
      else -> genError("Unsupported Python validation '$name' on $context")
    }
  }

private val lookaroundPrefixes = listOf("(?=", "(?!", "(?<=", "(?<!")

private fun String.containsLookaround(nestedClasses: Boolean = true): Boolean {
  var classDepth = 0
  var index = 0
  while (index < length) {
    when (this[index]) {
      '\\' -> index++
      '[' ->
        if (nestedClasses || classDepth == 0) {
          classDepth++
          // A leading ']' is a literal member, including after class negation.
          if (getOrNull(index + 1) == '^') index++
          if (getOrNull(index + 1) == ']') index++
        }
      ']' -> if (classDepth > 0) classDepth--
      '(' -> if (classDepth == 0 && lookaroundPrefixes.any { startsWith(it, index) }) return true
    }
    index++
  }
  // An unbalanced Rust class can be a valid Python class containing a literal '[' (e.g. [a[]).
  return nestedClasses && classDepth > 0 && containsLookaround(nestedClasses = false)
}

private fun String.renderExclusiveConstraint(
  pythonName: String,
  boundName: String,
  constraintName: String,
  context: String,
  constraints: Map<String, String>,
): PythonCodeBlock? =
  when (this) {
    "true" -> {
      if (boundName !in constraints) {
        genError("Python $context requires '$boundName' when '$constraintName' is true")
      }
      null
    }
    "false" -> null
    else ->
      PythonCodeBlock.of(
        "$pythonName=%L",
        pythonNumberLiteral("constraint '$constraintName' on $context"),
      )
  }

internal fun String.pythonNonNegativeIntegerLiteral(context: String): String {
  val parsed = parsePythonInteger(context)
  if (parsed.signum() < 0) {
    genError("Invalid negative integer $context: '$this'")
  }
  return parsed.toString()
}

internal fun String.pythonNumberLiteral(context: String): String = parsePythonNumber(context).toString()

private fun String.pythonPositiveNumberLiteral(context: String): String {
  val parsed = parsePythonNumber(context)
  if (parsed.signum() <= 0) {
    genError("Invalid non-positive number $context: '$this'")
  }
  return parsed.toString()
}

private fun String.parsePythonInteger(context: String): BigInteger =
  try {
    BigInteger(this)
  } catch (_: NumberFormatException) {
    genError("Invalid integer $context: '$this'")
  }

private fun String.parsePythonNumber(context: String): BigDecimal =
  try {
    BigDecimal(this)
  } catch (_: NumberFormatException) {
    genError("Invalid number $context: '$this'")
  }
