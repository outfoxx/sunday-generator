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

import io.outfoxx.sunday.generator.GeneratedOutputSelection
import io.outfoxx.sunday.generator.GeneratedTypeCategory
import io.outfoxx.sunday.generator.GenerationMode
import io.outfoxx.sunday.generator.ir.GeneratedApiIrExporter
import io.outfoxx.sunday.generator.ir.GeneratedApiIrOptions
import io.outfoxx.sunday.generator.python.tools.PythonCompiler
import io.outfoxx.sunday.generator.python.tools.compileModules
import io.outfoxx.sunday.generator.tools.pythonPlacement
import io.outfoxx.sunday.test.extensions.PythonRuntimeProfile
import io.outfoxx.sunday.test.extensions.RequiresPythonRuntime
import io.outfoxx.sunday.test.extensions.ResourceExtension
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Exercises generated Litestar subscriptions through the shared HTTP client. */
@RequiresPythonRuntime(PythonRuntimeProfile.LITESTAR)
@Tag("requests")
class PythonServerBehaviorTest : PythonTest() {
  @Test
  fun `HTTP subscriptions stream the shared server events`(compiler: PythonCompiler) {
    val folder = "server-adapters/behavior"
    val paths = Path.of(ResourceExtension.get("$folder/feeds.sources")).toFile().readLines()
    val api =
      GeneratedApiIrExporter(GeneratedApiIrOptions(generationMode = GenerationMode.Server))
        .export(paths.map(ResourceExtension::get))
    val modules =
      PythonLitestarIrGenerator(
        api,
        PythonGeneratorOptions(
          placement = pythonPlacement("behavior_api"),
          aggregateServices = true,
          aggregateServiceName = "Behavior",
        ),
      ).generateModules(GeneratedOutputSelection(GeneratedTypeCategory.entries.toSet()))
    for (name in listOf("wire.py", "feeds_litestar.py")) {
      Files.copy(
        Path.of(ResourceExtension.get("$folder/$name")),
        compiler.workDir.resolve(name),
        StandardCopyOption.REPLACE_EXISTING,
      )
    }
    assertTrue(compileModules(compiler, modules, smokeCode = "from feeds_litestar import verify; verify()"))
  }
}
