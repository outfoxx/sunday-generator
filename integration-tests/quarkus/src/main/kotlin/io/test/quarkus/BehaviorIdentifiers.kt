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

package io.test.quarkus

import io.test.quarkus.behavior.IdentifiersAPI
import jakarta.inject.Singleton
import org.jboss.resteasy.reactive.RestResponse
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** Returns the UUID values delivered by the generated resource. */
@Singleton
class BehaviorIdentifiers : IdentifiersAPI {
  private val calls = AtomicInteger()

  override fun read(
    id: UUID,
    other: UUID?,
    fallback: UUID,
  ): RestResponse<String> =
    RestResponse.ok(
      listOf(
        id.toString().uppercase(),
        other?.toString()?.uppercase() ?: "absent",
        fallback.toString().uppercase(),
        calls.incrementAndGet().toString(),
      ).joinToString("|"),
    )
}
