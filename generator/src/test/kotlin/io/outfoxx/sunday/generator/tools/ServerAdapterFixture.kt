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

package io.outfoxx.sunday.generator.tools

/** Source documents compiled by every generated HTTP server adapter. */
enum class ServerAdapterFixture(
  vararg val paths: String,
) {
  MixedParameters("raml/resource-gen/req-mixed-params-inline-types.raml"),
  CraftProject("raml/ir/craft-project.raml"),
  OpenAPI("openapi/ir/server-adapters.yaml"),
  AsyncAPI("asyncapi/ir/server-adapters.yaml"),
  StockRevisions("server-adapters/revisions.asyncapi.yaml"),
  ProjectEvents("openapi/ir/event-stream-framing-3.1.yaml", "asyncapi/ir/http-and-broker-events.yaml"),
  Composed(*OpenAPI.paths, *AsyncAPI.paths),
  CraftIdentity("raml/ir/composition-identity.raml"),
  CraftComposed(*CraftIdentity.paths, "server-adapters/stock.openapi.yaml", "server-adapters/counts.asyncapi.yaml"),
}
