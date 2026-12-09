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

import io.smallrye.mutiny.Multi
import io.test.quarkus.behavior.CursorAPI
import jakarta.inject.Singleton
import jakarta.ws.rs.core.Context
import jakarta.ws.rs.sse.OutboundSseEvent
import jakarta.ws.rs.sse.Sse

/** Emits a heartbeat, then resumes at the id provided by the client. */
@Singleton
class BehaviorCursor(
  @param:Context private val sse: Sse,
) : CursorAPI {
  override fun resume(lastEventID: String?): Multi<OutboundSseEvent> =
    if (lastEventID == "cursor/1") {
      Multi.createFrom().item(
        sse
          .newEventBuilder()
          .id("")
          .reconnectDelay(0)
          .data("resumed")
          .build(),
      )
    } else {
      Multi.createFrom().items(
        sse.newEventBuilder().comment("waiting").build(),
        sse
          .newEventBuilder()
          .id("cursor/1")
          .reconnectDelay(1200)
          .data("first")
          .build(),
      )
    }
}
