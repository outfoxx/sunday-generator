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

import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import io.outfoxx.sunday.generator.GenerationMode
import io.outfoxx.sunday.generator.ir.GeneratedApiIrExporter
import io.outfoxx.sunday.generator.ir.GeneratedApiIrOptions
import io.outfoxx.sunday.generator.ir.GeneratedSseServerResponseMode

/** Generates Hummingbird route registration and delegate protocols for a Swift server. */
class SwiftHummingbirdGenerateCommand :
  SwiftGenerateCommand(name = "swift/hummingbird", help = "Generate Swift server routes for Hummingbird") {
  private val sseServerResponseMode by option(
    "-sse-response-mode",
    help = "SSE delegate representation (typed, outbound-event, or raw)",
  ).choice(
    "typed" to GeneratedSseServerResponseMode.TYPED,
    "outbound-event" to GeneratedSseServerResponseMode.OUTBOUND_EVENT,
    "raw" to GeneratedSseServerResponseMode.RAW,
  ).default(GeneratedSseServerResponseMode.TYPED)

  override fun run() {
    val api =
      GeneratedApiIrExporter(
        GeneratedApiIrOptions(
          placement = placementConfiguration(),
          openApiReferences = openApiReferenceOptions(),
          deriveServicesFromTags = servicesFromTags,
          autoPatchable = autoPatchable,
          generationMode = GenerationMode.Server,
        ),
      ).export(files.map { it.toURI() })
    val options =
      SwiftSundayOptions(
        problemBaseUri,
        mediaTypes.toList(),
        serviceSuffix,
        aggregateServices = aggregateServices,
        aggregateServiceName = aggregateServiceName,
        servicesFromTags = servicesFromTags,
        generateBrokerServices = generateBrokerServices,
        preserveUnknownFields = preserveUnknownFields,
        profile = profile,
        defaultTolerance = defaultTolerance,
        generateClientConfig = false,
        useSundayCore = true,
        sseServerResponseMode = sseServerResponseMode,
      )
    SwiftSundayIrGenerator(api, typeRegistry, options, GenerationMode.Server).generateServiceTypes()
    typeRegistry.generateFiles(outputSelection, outputDirectory.toPath())
  }
}
