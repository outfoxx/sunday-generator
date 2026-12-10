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

package io.outfoxx.sunday.generator

enum class APIAnnotationName(
  val id: String,
  private val modeSpecific: Boolean,
) {

  ApiId("apiId", false),
  Service("service", false),
  OperationId("operationId", false),
  ModelName("modelName", false),

  ServiceName("name", false),
  ServiceGroup("group", false),

  Placement("placement", false),
  TypeScriptImport("typeScriptImport", false),

  KotlinType("kotlinType", true),
  KotlinImpl("kotlinImplementation", true),

  TypeScriptType("typeScriptType", false),
  TypeScriptImpl("typeScriptImplementation", false),

  SwiftType("swiftType", false),
  SwiftIdentifiable("swiftIdentifiable", false),
  SwiftIdentifiableSeparator("swiftIdentifiableSeparator", false),
  SwiftIdentifiableNilValue("swiftIdentifiableNilValue", false),
  SwiftImpl("swiftImplementation", false),

  Nested("nested", false),

  ExternalDiscriminator("externalDiscriminator", false),
  ExternallyDiscriminated("externallyDiscriminated", false),

  Patchable("patchable", false),
  WrapperType("wrapperType", false),
  UnknownValue("unknownValue", false),
  Tolerance("tolerance", false),

  ProblemBaseUri("problemBaseUri", false),
  ProblemBaseUriParams("problemUriParams", false),
  ProblemTypes("problemTypes", false),
  Problems("problems", false),

  Nullify("nullify", false),
  Policy("policy", false),
  Security("security", false),
  QuarkusConfig("quarkus-config", false),
  SecurityProfile("security-profile", false),
  Zanzibar("zanzibar", false),

  Exclude("exclude", true),

  // Sunday
  EventSource("eventSource", false),
  EventStream("eventStream", false),

  RequestOnly("requestOnly", false),
  ResponseOnly("responseOnly", false),

  // JAX-RS
  Asynchronous("asynchronous", false),
  Reactive("reactive", false),
  SSE("sse", true),
  SseServerResponseMode("sseServerResponseMode", false),
  JsonBody("jsonBody", true),

  JaxrsContext("jaxrsContext", true),
  JaxrsRestClient("jaxrsRestClient", false),

  ;

  fun matches(
    test: String,
    generationMode: GenerationMode? = null,
  ) = if (modeSpecific && generationMode != null) {
    test == "$id:${generationMode.name.lowercase()}" ||
      test == "sunday-$id-${generationMode.name.lowercase()}" ||
      test == "sunday.$id.${generationMode.name.lowercase()}"
  } else {
    test == id || test == "sunday-$id" || test == "sunday.$id"
  }

  override fun toString() = id
}
