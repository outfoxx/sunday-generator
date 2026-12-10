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

package io.outfoxx.sunday.generator.ir

import io.outfoxx.sunday.generator.genError

/** A schema's override of Swift's default Identifiable generation. */
data class GeneratedSwiftIdentity(
  val enabled: Boolean,
  val properties: List<String> = emptyList(),
  val separator: String = DEFAULT_SEPARATOR,
  val nilValue: String = "",
) {
  companion object {
    private const val DEFAULT_SEPARATOR = ":"

    /** Parses a boolean override or an ordered list of schema property names. */
    fun parse(
      value: Any?,
      separator: Any?,
      nilValue: Any?,
      context: String,
    ): GeneratedSwiftIdentity? {
      if (value == null || value is Boolean) {
        if (separator != null || nilValue != null) {
          genError("$context requires a composite identity to set a separator or nil value")
        }
        return value?.let { GeneratedSwiftIdentity(it) }
      }

      val properties =
        when (value) {
          is String -> value.split(',').map(String::trim)
          is List<*> ->
            value.map { it as? String ?: genError("$context property names must be strings") }
          else -> genError("$context must be a boolean or a list of property names")
        }
      if (properties.isEmpty() || properties.any(String::isBlank) || properties.distinct().size != properties.size) {
        genError("$context must list non-empty, distinct property names")
      }
      if (separator != null && separator !is String) {
        genError("$context separator must be a string")
      }
      if (nilValue != null && nilValue !is String) {
        genError("$context nil value must be a string")
      }
      return GeneratedSwiftIdentity(true, properties, separator ?: DEFAULT_SEPARATOR, nilValue.orEmpty())
    }
  }
}

private const val SWIFT_IDENTIFIABLE = "x-sunday-swift-identifiable"
private const val SWIFT_IDENTIFIABLE_SEPARATOR = "x-sunday-swift-identifiable-separator"
private const val SWIFT_IDENTIFIABLE_NIL_VALUE = "x-sunday-swift-identifiable-nil-value"

internal val swiftIdentityExtensions =
  setOf(SWIFT_IDENTIFIABLE, SWIFT_IDENTIFIABLE_SEPARATOR, SWIFT_IDENTIFIABLE_NIL_VALUE)

/** Reads the Swift identity extensions shared by the native schema frontends. */
internal fun Map<*, *>.swiftIdentity(context: String): GeneratedSwiftIdentity? =
  GeneratedSwiftIdentity.parse(
    this[SWIFT_IDENTIFIABLE],
    this[SWIFT_IDENTIFIABLE_SEPARATOR],
    this[SWIFT_IDENTIFIABLE_NIL_VALUE],
    "$context $SWIFT_IDENTIFIABLE",
  )
