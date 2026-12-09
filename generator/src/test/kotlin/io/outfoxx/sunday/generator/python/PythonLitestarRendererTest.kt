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

import io.outfoxx.sunday.generator.ir.GeneratedModel
import io.outfoxx.sunday.generator.ir.GeneratedModelProperty
import io.outfoxx.sunday.generator.ir.GeneratedOperation
import io.outfoxx.sunday.generator.ir.GeneratedParameter
import io.outfoxx.sunday.generator.ir.GeneratedPayload
import io.outfoxx.sunday.generator.ir.GeneratedResponse
import io.outfoxx.sunday.generator.ir.GeneratedService
import io.outfoxx.sunday.generator.ir.GeneratedSourceSpec
import io.outfoxx.sunday.generator.ir.GeneratedStreaming
import io.outfoxx.sunday.generator.ir.GeneratedTypeRef
import io.outfoxx.sunday.generator.python.tools.PythonCompiler
import io.outfoxx.sunday.generator.python.tools.compileModules
import io.outfoxx.sunday.generator.tools.CompiledGeneratedSources
import io.outfoxx.sunday.generator.tools.GeneratedCodeLanguage
import io.outfoxx.sunday.generator.tools.assertPythonSnapshot
import io.outfoxx.sunday.test.extensions.PythonRuntimeProfile
import io.outfoxx.sunday.test.extensions.RequiresPythonRuntime
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@RequiresPythonRuntime(PythonRuntimeProfile.LITESTAR)
class PythonLitestarRendererTest : PythonTest() {

  @Test
  fun `formatted parameters validate the wire string before delegate conversion`(compiler: PythonCompiler) {
    val service =
      GeneratedService(
        "Items",
        operations =
          listOf(
            GeneratedOperation(
              "lookup",
              "GET",
              "/items/{id}",
              parameters =
                listOf(
                  GeneratedParameter(
                    "id",
                    GeneratedParameter.Location.PATH,
                    GeneratedTypeRef.scalar("string", format = "uuid"),
                    required = true,
                    validation = mapOf("minLength" to "36", "maxLength" to "36", "pattern" to "^[A-F]"),
                  ),
                  GeneratedParameter(
                    "day",
                    GeneratedParameter.Location.QUERY,
                    GeneratedTypeRef.scalar("string", format = "date"),
                    defaultValue = "2026-12-08",
                    validation = mapOf("pattern" to "^2026-"),
                  ),
                ),
              responses = listOf(GeneratedResponse(status = 204)),
            ),
          ),
      )
    assertTrue(
      compileModules(
        compiler,
        listOf(PythonModuleBuilder("api/__init__.py").build(), PythonLitestarRenderer("api").renderService(service)),
        smokeCode =
          """
          from datetime import date
          from uuid import UUID
          from litestar import Litestar
          from litestar.testing import TestClient
          from api.items_server import create_items_router

          calls = []
          class Delegate:
              async def lookup(self, id, day):
                  calls.append((id, day))

          identifier = "ABCDEFAB-1234-1234-1234-123456789ABC"
          with TestClient(Litestar([create_items_router(Delegate())])) as client:
              for suffix in ["", "?day=2026-12-09"]:
                  response = client.get(f"/items/{identifier}{suffix}")
                  assert response.status_code == 204, response.text
              for path in [identifier.lower(), identifier.replace("-", ""), "A" * 36,
                           identifier + "?day=2025-12-08", identifier + "?day=2026-02-30"]:
                  response = client.get("/items/" + path)
                  assert response.status_code == 400, response.text
          assert calls == [(UUID(identifier), date(2026, 12, 8)), (UUID(identifier), date(2026, 12, 9))], calls
          """.trimIndent(),
      ),
    )
  }

  @Test
  fun `generates litestar server stub for first operation`(compiler: PythonCompiler) {
    val initModule = PythonModuleBuilder("turnpost_api/__init__.py").build()
    val modelsModule =
      PythonModelRenderer("turnpost_api")
        .renderModels(
          listOf(
            GeneratedModel(
              name = "ProjectView",
              kind = GeneratedModel.Kind.OBJECT,
              properties =
                listOf(
                  GeneratedModelProperty("projectId", GeneratedTypeRef.scalar("string"), required = true),
                  GeneratedModelProperty("name", GeneratedTypeRef.scalar("string"), required = true),
                ),
              source = GeneratedSourceSpec(GeneratedSourceSpec.Kind.OPENAPI, "memory"),
            ),
            GeneratedModel(
              name = "ProjectQuery",
              kind = GeneratedModel.Kind.OBJECT,
              properties =
                listOf(
                  GeneratedModelProperty(
                    "tags",
                    GeneratedTypeRef(
                      kind = GeneratedTypeRef.Kind.ARRAY,
                      name = "tags",
                      arguments = listOf(GeneratedTypeRef.scalar("string")),
                    ),
                    required = true,
                  ),
                ),
              source = GeneratedSourceSpec(GeneratedSourceSpec.Kind.OPENAPI, "memory"),
            ),
            GeneratedModel(
              name = "Configuration",
              kind = GeneratedModel.Kind.OBJECT,
              properties =
                listOf(
                  GeneratedModelProperty("name", GeneratedTypeRef.scalar("string"), required = true),
                ),
              source = GeneratedSourceSpec(GeneratedSourceSpec.Kind.OPENAPI, "memory"),
            ),
            GeneratedModel(
              name = "UpdateProjectRequest",
              kind = GeneratedModel.Kind.OBJECT,
              properties =
                listOf(
                  GeneratedModelProperty(
                    "displayName",
                    GeneratedTypeRef.scalar("string"),
                    required = true,
                    serializationName = "displayName",
                  ),
                ),
              source = GeneratedSourceSpec(GeneratedSourceSpec.Kind.OPENAPI, "memory"),
            ),
            GeneratedModel(
              name = "EventEnvelope",
              kind = GeneratedModel.Kind.OBJECT,
              properties =
                listOf(
                  GeneratedModelProperty("type", GeneratedTypeRef.scalar("string"), required = true),
                  GeneratedModelProperty(
                    "data",
                    GeneratedTypeRef.named("EventData"),
                    required = true,
                    externalDiscriminator = "type",
                  ),
                ),
              source = GeneratedSourceSpec(GeneratedSourceSpec.Kind.OPENAPI, "memory"),
            ),
            GeneratedModel(
              name = "EventData",
              kind = GeneratedModel.Kind.OBJECT,
              discriminatorMappings = mapOf("project.created" to GeneratedTypeRef.named("ProjectCreatedData")),
              source = GeneratedSourceSpec(GeneratedSourceSpec.Kind.OPENAPI, "memory"),
            ),
            GeneratedModel(
              name = "ProjectCreatedData",
              kind = GeneratedModel.Kind.OBJECT,
              inherits = listOf(GeneratedTypeRef.named("EventData")),
              discriminatorValue = "project.created",
              properties =
                listOf(
                  GeneratedModelProperty("projectId", GeneratedTypeRef.scalar("string"), required = true),
                ),
              source = GeneratedSourceSpec(GeneratedSourceSpec.Kind.OPENAPI, "memory"),
            ),
          ),
        )
    val serviceModule =
      PythonLitestarRenderer("turnpost_api")
        .renderService(
          GeneratedService(
            name = "Projects",
            operations =
              listOf(
                GeneratedOperation(
                  id = "getProject",
                  method = "GET",
                  path = "/projects/{projectId}",
                  parameters =
                    listOf(
                      GeneratedParameter(
                        name = "projectId",
                        location = GeneratedParameter.Location.PATH,
                        type = GeneratedTypeRef.scalar("string"),
                        required = true,
                      ),
                      GeneratedParameter(
                        name = "sessionId",
                        location = GeneratedParameter.Location.COOKIE,
                        type = GeneratedTypeRef.scalar("string"),
                        serializationName = "session-id",
                        required = true,
                      ),
                    ),
                  responses =
                    listOf(
                      GeneratedResponse(
                        status = 200,
                        type = GeneratedTypeRef.named("ProjectView"),
                        mediaTypes = listOf("application/json"),
                        headers =
                          listOf(
                            GeneratedParameter(
                              name = "xRevision",
                              location = GeneratedParameter.Location.HEADER,
                              type = GeneratedTypeRef.scalar("integer"),
                              serializationName = "X-Revision",
                              required = true,
                            ),
                          ),
                      ),
                    ),
                ),
                GeneratedOperation(
                  id = "updateProject",
                  method = "PUT",
                  path = "/projects/{projectId}",
                  parameters =
                    listOf(
                      GeneratedParameter(
                        name = "projectId",
                        location = GeneratedParameter.Location.PATH,
                        type = GeneratedTypeRef.scalar("string"),
                        required = true,
                      ),
                      GeneratedParameter(
                        name = "includeArchived",
                        location = GeneratedParameter.Location.QUERY,
                        type = GeneratedTypeRef.scalar("boolean"),
                        serializationName = "includeArchived",
                        defaultValue = false,
                      ),
                      GeneratedParameter(
                        name = "xTraceId",
                        location = GeneratedParameter.Location.HEADER,
                        type = GeneratedTypeRef.scalar("string"),
                        serializationName = "X-Trace-Id",
                        required = true,
                      ),
                    ),
                  requestBody =
                    GeneratedPayload(
                      type = GeneratedTypeRef.named("UpdateProjectRequest"),
                      mediaTypes = listOf("application/json"),
                    ),
                  responses =
                    listOf(
                      GeneratedResponse(
                        status = 200,
                        type = GeneratedTypeRef.named("ProjectView"),
                        mediaTypes = listOf("application/json"),
                      ),
                    ),
                ),
                GeneratedOperation(
                  id = "createProject",
                  method = "POST",
                  path = "/projects",
                  requestBody =
                    GeneratedPayload(
                      type = GeneratedTypeRef.named("UpdateProjectRequest"),
                      mediaTypes = listOf("application/json"),
                    ),
                  responses =
                    listOf(
                      GeneratedResponse(
                        status = 202,
                        type = GeneratedTypeRef.named("ProjectView"),
                        mediaTypes = listOf("application/json"),
                      ),
                    ),
                ),
                GeneratedOperation(
                  id = "listProjects",
                  method = "GET",
                  path = "/projects",
                  queryString = GeneratedTypeRef.named("ProjectQuery"),
                  responses =
                    listOf(
                      GeneratedResponse(
                        status = 200,
                        type =
                          GeneratedTypeRef(
                            kind = GeneratedTypeRef.Kind.ARRAY,
                            name = "projects",
                            arguments = listOf(GeneratedTypeRef.named("ProjectView")),
                          ),
                        mediaTypes = listOf("application/json"),
                      ),
                    ),
                ),
                GeneratedOperation(
                  id = "putConfiguration",
                  method = "POST",
                  path = "/configuration",
                  requestBody =
                    GeneratedPayload(
                      type = GeneratedTypeRef.named("Configuration"),
                      mediaTypes = listOf("application/yaml"),
                    ),
                  responses =
                    listOf(
                      GeneratedResponse(
                        status = 200,
                        type = GeneratedTypeRef.named("Configuration"),
                        mediaTypes = listOf("application/yaml"),
                      ),
                    ),
                ),
                GeneratedOperation(
                  id = "headProject",
                  method = "HEAD",
                  path = "/projects/{projectId}",
                  parameters =
                    listOf(
                      GeneratedParameter(
                        name = "projectId",
                        location = GeneratedParameter.Location.PATH,
                        type = GeneratedTypeRef.scalar("string"),
                        required = true,
                      ),
                    ),
                  responses = listOf(GeneratedResponse(status = 200)),
                ),
                GeneratedOperation(
                  id = "optionsProjects",
                  method = "OPTIONS",
                  path = "/projects",
                  responses = listOf(GeneratedResponse(status = 204)),
                ),
                GeneratedOperation(
                  id = "deleteProjectAvatar",
                  method = "DELETE",
                  path = "/projects/{projectId}/avatar",
                  parameters =
                    listOf(
                      GeneratedParameter(
                        name = "projectId",
                        location = GeneratedParameter.Location.PATH,
                        type = GeneratedTypeRef.scalar("string"),
                        required = true,
                      ),
                    ),
                  responses =
                    listOf(
                      GeneratedResponse(status = 204),
                      GeneratedResponse(
                        status = 400,
                        type = GeneratedTypeRef.named("ProjectView"),
                        mediaTypes = listOf("application/problem+json"),
                      ),
                    ),
                ),
              ),
          ),
        )
    val eventsModule =
      PythonLitestarRenderer("turnpost_api")
        .renderService(
          GeneratedService(
            name = "Events",
            operations =
              listOf(
                GeneratedOperation(
                  id = "streamProjectEvents",
                  method = "GET",
                  path = "/events",
                  streaming = GeneratedStreaming(kind = GeneratedStreaming.Kind.EVENT_STREAM),
                  responses =
                    listOf(
                      GeneratedResponse(
                        status = 200,
                        type = GeneratedTypeRef.named("EventEnvelope"),
                        mediaTypes = listOf("text/event-stream"),
                      ),
                    ),
                ),
              ),
          ),
        )

    assertTrue(
      compileModules(
        compiler,
        listOf(initModule, modelsModule, serviceModule, eventsModule),
        importModules = listOf("turnpost_api.events_server", "turnpost_api.projects_server"),
        smokeCode =
          """
          from collections.abc import AsyncIterator

          from litestar import Litestar
          from litestar.testing import TestClient
          from sunday.litestar import ServerResponse, SundayPlugin

          from turnpost_api.events_server import EventsService, create_events_router
          from turnpost_api.models import (
              EventEnvelope,
              Configuration,
              ProjectCreatedData,
              ProjectQuery,
              ProjectView,
              UpdateProjectRequest,
          )
          from turnpost_api.projects_server import (
              GetProjectResponseHeaders,
              ProjectsService,
              create_projects_router,
          )


          class ProjectsImplementation:
              async def get_project(
                  self,
                  project_id: str,
                  session_id: str,
              ) -> ServerResponse[ProjectView, GetProjectResponseHeaders]:
                  assert session_id == "session-1"
                  return ServerResponse(
                      ProjectView(projectId=project_id, name="Roadmap"),
                      {"X-Revision": 7},
                  )

              async def update_project(
                  self,
                  project_id: str,
                  body: UpdateProjectRequest,
                  x_trace_id: str,
                  include_archived: bool | None = False,
              ) -> ProjectView:
                  assert include_archived is True
                  assert x_trace_id == "trace-1"
                  return ProjectView(projectId=project_id, name=body.display_name)

              async def create_project(self, body: UpdateProjectRequest) -> ProjectView:
                  return ProjectView(projectId="project-2", name=body.display_name)

              async def list_projects(self, query_string: ProjectQuery) -> list[ProjectView]:
                  assert query_string.tags == ["one", "two"]
                  return [ProjectView(projectId="project-1", name="Roadmap")]

              async def put_configuration(self, body: Configuration) -> Configuration:
                  return body

              async def head_project(self, project_id: str) -> None:
                  assert project_id == "project-1"

              async def options_projects(self) -> None:
                  return None

              async def delete_project_avatar(self, project_id: str) -> None:
                  assert project_id == "project-1"


          class EventsImplementation:
              async def stream_project_events(self) -> AsyncIterator[EventEnvelope]:
                  yield EventEnvelope(type="project.created", data=ProjectCreatedData(project_id="project-1"))


          service: ProjectsService = ProjectsImplementation()
          events_service: EventsService = EventsImplementation()
          app = Litestar(
              route_handlers=[create_projects_router(service), create_events_router(events_service)],
              plugins=[SundayPlugin()],
          )

          with TestClient(app=app) as client:
              response = client.get("/projects/project-1", cookies={"session-id": "session-1"})

          assert response.status_code == 200
          assert response.json() == {"projectId": "project-1", "name": "Roadmap"}
          assert response.headers["X-Revision"] == "7"

          with TestClient(app=app) as client:
              response = client.put(
                  "/projects/project-1?includeArchived=true",
                  headers={"X-Trace-Id": "trace-1"},
                  json={"displayName": "Updated"},
              )

          assert response.status_code == 200
          assert response.json() == {"projectId": "project-1", "name": "Updated"}

          with TestClient(app=app) as client:
              response = client.post("/projects", json={"displayName": "Created"})

          assert response.status_code == 202
          assert response.json() == {"projectId": "project-2", "name": "Created"}

          with TestClient(app=app) as client:
              response = client.get("/projects?tags=one&tags=two")

          assert response.status_code == 200
          assert response.json() == [{"projectId": "project-1", "name": "Roadmap"}]

          with TestClient(app=app) as client:
              response = client.post(
                  "/configuration",
                  content="name: Roadmap",
                  headers={"content-type": "application/yaml"},
              )

          assert response.status_code == 200
          assert response.headers["content-type"].startswith("application/yaml")
          assert response.text == "name: Roadmap\n"

          with TestClient(app=app) as client:
              response = client.head("/projects/project-1")

          assert response.status_code == 200
          assert response.content == b""

          with TestClient(app=app) as client:
              response = client.options("/projects")

          assert response.status_code == 204
          assert response.content == b""

          with TestClient(app=app) as client:
              response = client.delete("/projects/project-1/avatar")

          assert response.status_code == 204
          assert response.content == b""

          with TestClient(app=app) as client:
              response = client.get("/events")

          assert response.status_code == 200
          assert "project.created" in response.text
          assert "project-1" in response.text
          """.trimIndent(),
      ),
    )

    assertPythonSnapshot(
      "PythonLitestarRendererTest/projects_server.py",
      CompiledGeneratedSources.source(GeneratedCodeLanguage.Python, "turnpost_api/projects_server.py"),
    )
    assertPythonSnapshot(
      "PythonLitestarRendererTest/events_server.py",
      CompiledGeneratedSources.source(GeneratedCodeLanguage.Python, "turnpost_api/events_server.py"),
    )
  }
}
