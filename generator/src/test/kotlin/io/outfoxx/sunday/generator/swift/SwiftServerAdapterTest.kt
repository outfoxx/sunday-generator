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

package io.outfoxx.sunday.generator.swift

import io.outfoxx.sunday.generator.GeneratedOutputSelection
import io.outfoxx.sunday.generator.GeneratedTypeCategory
import io.outfoxx.sunday.generator.GenerationMode
import io.outfoxx.sunday.generator.ir.GeneratedApiIrExporter
import io.outfoxx.sunday.generator.ir.GeneratedApiIrOptions
import io.outfoxx.sunday.generator.ir.GeneratedSseServerResponseMode
import io.outfoxx.sunday.generator.swift.tools.SwiftCompiler
import io.outfoxx.sunday.generator.swift.tools.compileAndTestGeneratedFiles
import io.outfoxx.sunday.generator.swift.tools.compileGeneratedFiles
import io.outfoxx.sunday.generator.tools.ServerAdapterFixture
import io.outfoxx.sunday.test.extensions.RequiresHummingbird
import io.outfoxx.sunday.test.extensions.ResourceExtension
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Compiles the shared adapter contracts against the server runtime. */
@SwiftTest
@RequiresHummingbird
class SwiftServerAdapterTest {

  @ParameterizedTest
  @EnumSource(ServerAdapterFixture::class)
  fun `shared server contracts compile and composed routes enforce their bindings`(
    fixture: ServerAdapterFixture,
    compiler: SwiftCompiler,
  ) {
    generate(compiler, fixture.paths.toList())
    if (fixture == ServerAdapterFixture.Composed) {
      Files.copy(
        Path.of(ResourceExtension.get("server-adapters/users-http.json")),
        compiler.workDir.resolve("users-http.json"),
        StandardCopyOption.REPLACE_EXISTING,
      )
      Files.createDirectories(compiler.testsDir)
      Files.copy(
        Path.of(ResourceExtension.get("server-adapters/Check.swift")),
        compiler.testsDir.resolve("Check.swift"),
      )
      assertTrue(compileAndTestGeneratedFiles(compiler))
    } else {
      assertTrue(compileGeneratedFiles(compiler))
    }
  }

  @ParameterizedTest
  @ValueSource(strings = ["Feeds", "Policies", "Transfer", "Envelope", "Metadata", "Raw"])
  fun `generated routes implement the shared server behaviors`(
    suite: String,
    compiler: SwiftCompiler,
  ) {
    val folder = "server-adapters/behavior"
    val paths =
      when (suite) {
        "Feeds" -> Path.of(ResourceExtension.get("$folder/feeds.sources")).toFile().readLines()
        "Metadata" -> listOf("$folder/metadata.yaml")
        "Policies" -> listOf("$folder/policies.yaml")
        "Transfer" -> listOf("$folder/transfer.yaml", "$folder/download.yaml")
        else -> listOf("$folder/changes.raml")
      }
    val mode =
      when (suite) {
        "Raw" -> GeneratedSseServerResponseMode.RAW
        "Envelope", "Metadata" -> GeneratedSseServerResponseMode.OUTBOUND_EVENT
        else -> GeneratedSseServerResponseMode.TYPED
      }
    generate(compiler, paths, mode)
    Files.createDirectories(compiler.testsDir)
    for (name in listOf("$suite.swift", "Listener.swift")) {
      Files.copy(Path.of(ResourceExtension.get("$folder/$name")), compiler.testsDir.resolve(name))
    }
    val scripts = listOf("wire.py", "upload.py")
    for (name in scripts) {
      Files.copy(
        Path.of(ResourceExtension.get("$folder/$name")),
        compiler.workDir.resolve(name),
        StandardCopyOption.REPLACE_EXISTING,
      )
    }
    try {
      assertTrue(compileAndTestGeneratedFiles(compiler))
    } finally {
      scripts.forEach { Files.deleteIfExists(compiler.workDir.resolve(it)) }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = ["Forms", "UUIDs"])
  fun `generated routes decode typed request values`(
    suite: String,
    compiler: SwiftCompiler,
  ) {
    val folder = "server-adapters/behavior"
    generate(compiler, listOf("$folder/${suite.lowercase()}.yaml"))
    Files.createDirectories(compiler.testsDir)
    Files.copy(Path.of(ResourceExtension.get("$folder/$suite.swift")), compiler.testsDir.resolve("$suite.swift"))
    assertTrue(compileAndTestGeneratedFiles(compiler))
  }

  private fun generate(
    compiler: SwiftCompiler,
    paths: List<String>,
    mode: GeneratedSseServerResponseMode = GeneratedSseServerResponseMode.TYPED,
  ) {
    val api =
      GeneratedApiIrExporter(GeneratedApiIrOptions(generationMode = GenerationMode.Server))
        .export(paths.map(ResourceExtension::get))
    val registry = SwiftTypeRegistry(emptySet())
    SwiftSundayIrGenerator(
      api,
      registry,
      SwiftSundayOptions(
        "https://example.org",
        emptyList(),
        "API",
        aggregateServices = true,
        sseServerResponseMode = mode,
        useSundayCore = true,
        profile = "resilience",
      ),
      GenerationMode.Server,
    ).generateServiceTypes()
    registry.generateFiles(GeneratedOutputSelection(GeneratedTypeCategory.entries.toSet()), compiler.srcDir)
  }
}
