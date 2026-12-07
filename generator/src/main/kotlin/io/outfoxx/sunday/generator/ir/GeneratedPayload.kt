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

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * Request or response payload metadata.
 */
data class GeneratedPayload(
  val type: GeneratedTypeRef,
  val mediaTypes: List<String> = listOf(),
  val payloads: List<GeneratedPayloadOption> = listOf(),
  val examples: List<GeneratedExample> = listOf(),
  val streaming: GeneratedModeFlag? = null,
  val documentation: GeneratedDocumentation? = null,
  /** Whether a request must contain an entity, independently of its schema nullability. */
  @get:JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = RequiredByDefault::class)
  val required: Boolean = true,
  /** OpenAPI Encoding Objects keyed by multipart property wire name. */
  @get:JsonInclude(JsonInclude.Include.NON_EMPTY)
  val multipartEncoding: Map<String, Map<String, Any?>> = emptyMap(),
) {
  /** Omits the legacy default while retaining false under the IR mapper's NON_DEFAULT policy. */
  class RequiredByDefault {
    // Jackson CUSTOM inclusion calls equals with the property value, not another filter instance.
    @Suppress("kotlin:S2097")
    override fun equals(other: Any?): Boolean = other is Boolean && other

    override fun hashCode(): Int = true.hashCode()
  }
}
