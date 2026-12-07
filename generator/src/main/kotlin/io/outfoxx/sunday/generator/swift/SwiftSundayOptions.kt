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

import io.outfoxx.sunday.generator.GenerationOptions
import io.outfoxx.sunday.generator.Tolerance
import io.outfoxx.sunday.generator.UnknownFieldPreservation
import io.outfoxx.sunday.generator.ir.GeneratedSseServerResponseMode

/**
 * Options for Swift/Sunday generation.
 */
class SwiftSundayOptions(
  defaultProblemBaseUri: String,
  defaultMediaTypes: List<String>,
  serviceSuffix: String,
  val aggregateServices: Boolean = false,
  val aggregateServiceName: String? = null,
  val servicesFromTags: Boolean = false,
  generateBrokerServices: Boolean = false,
  preserveUnknownFields: UnknownFieldPreservation = UnknownFieldPreservation.Schema,
  profile: String? = null,
  defaultTolerance: Tolerance = Tolerance.Response,
  /** Generate server configurations and application-supplied transport factories. */
  val generateClientConfig: Boolean = true,
  /** Import portable model primitives from the SundayCore product. */
  val useSundayCore: Boolean = false,
  /** Selects the stream element representation for Hummingbird server delegates. */
  val sseServerResponseMode: GeneratedSseServerResponseMode = GeneratedSseServerResponseMode.TYPED,
) : GenerationOptions(
    defaultProblemBaseUri,
    defaultMediaTypes,
    serviceSuffix,
    generateBrokerServices,
    preserveUnknownFields,
    profile,
    defaultTolerance,
  )
