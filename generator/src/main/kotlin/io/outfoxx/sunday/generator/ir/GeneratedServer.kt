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

/**
 * Source server metadata for a generated API transport.
 */
data class GeneratedServer(
  val name: String? = null,
  val url: String,
  val protocol: String? = null,
  val protocolVersion: String? = null,
  val variables: List<GeneratedParameter> = listOf(),
  val auth: GeneratedAuth? = null,
  val bindings: List<GeneratedProtocolBinding> = listOf(),
  val documentation: GeneratedDocumentation? = null,
  /** Retrieval location used to resolve relative server URLs. */
  val sourceUri: String? = null,
  /** Default client security profile for this server; independent of policy profiles. */
  val securityProfile: String? = null,
)

/** Whether an HTTP generator can expose subscriptions from this service's selected servers. */
internal fun GeneratedService.allowsHttpSubscriptions(): Boolean =
  servers.none { it.protocol != null } ||
    servers.any {
      it.protocol.equals("http", ignoreCase = true) ||
        it.protocol.equals("https", ignoreCase = true) ||
        it.url.startsWith("http://", ignoreCase = true) ||
        it.url.startsWith("https://", ignoreCase = true)
    }
