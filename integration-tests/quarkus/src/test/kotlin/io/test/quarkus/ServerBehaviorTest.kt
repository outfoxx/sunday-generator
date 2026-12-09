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

import io.quarkus.test.common.http.TestHTTPResource
import io.quarkus.test.junit.QuarkusTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.net.URI
import java.nio.file.Path

/** Runs the portable black-box checks against real generated Quarkus endpoints. */
@QuarkusTest
class ServerBehaviorTest {
  @TestHTTPResource
  lateinit var baseUri: URI

  @ParameterizedTest
  @ValueSource(strings = ["feeds", "metadata", "policies", "transfer", "uuids"])
  fun `generated routes implement the shared server behaviors`(suite: String) {
    val script = Path.of(requireNotNull(javaClass.getResource("/server-adapters/behavior/wire.py")).toURI())
    val process =
      ProcessBuilder("python3", "-B", script.toString(), baseUri.toString(), suite, "--quarkus")
        .redirectErrorStream(true)
        .start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    assertEquals(0, process.waitFor(), output)
  }
}
