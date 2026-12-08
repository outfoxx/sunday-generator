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
import io.smallrye.mutiny.subscription.MultiEmitter
import io.test.quarkus.behavior.SessionsAPI
import jakarta.inject.Singleton
import org.jboss.resteasy.reactive.RestResponse
import java.util.concurrent.ConcurrentHashMap

/** Keeps each SSE publisher idle until its client disconnects or its control route closes it. */
@Singleton
class BehaviorSessions : SessionsAPI {
  private val sessions = ConcurrentHashMap<String, MultiEmitter<in String>>()

  override fun subscribe(key: String): Multi<String> =
    Multi.createFrom().emitter { out ->
      sessions[key] = out
      out.onTermination { sessions.remove(key, out) }
      out.emit("ready")
    }

  override fun active(key: String): RestResponse<Boolean> = RestResponse.ok(sessions.containsKey(key))

  override fun stop(key: String): RestResponse<Unit> {
    sessions[key]?.complete()
    return RestResponse.noContent()
  }
}
