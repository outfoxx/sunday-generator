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
import io.test.quarkus.behavior.OrderBusyProblem
import io.test.quarkus.behavior.TransferAPI
import io.test.quarkus.behavior.UploadProgress
import io.test.quarkus.behavior.UploadReceipt
import io.vertx.mutiny.core.buffer.Buffer
import jakarta.inject.Singleton
import org.jboss.resteasy.reactive.RestResponse
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Reports progress as the generated streaming parameter delivers each buffer. */
@Singleton
class BehaviorUploads : TransferAPI {
  private class Progress {
    val attempts = AtomicInteger()
    val bytes = AtomicInteger()
    val active = AtomicInteger()
  }

  private val uploads = ConcurrentHashMap<String, Progress>()

  override fun uploadProgress(uploadId: String): RestResponse<UploadProgress> {
    val state = uploads.computeIfAbsent(uploadId) { Progress() }
    return RestResponse.ok(UploadProgress(state.attempts.get(), state.bytes.get(), state.active.get()))
  }

  override fun streamUpload(
    uploadId: String,
    scenario: String,
    body: Multi<Buffer>,
  ): RestResponse<UploadReceipt> {
    val state = uploads.computeIfAbsent(uploadId) { Progress() }
    val attempt = state.attempts.incrementAndGet()
    state.active.incrementAndGet()
    try {
      if (scenario == "retry-before-read" && attempt == 1) throw OrderBusyProblem()
      if (scenario == "ignore-body") return RestResponse.ok(UploadReceipt(0, ""))
      var checksum = 0xcbf29ce484222325uL
      body
        .onItem()
        .invoke { item ->
          state.bytes.addAndGet(item.length())
          for (byte in item.bytes) checksum = (checksum xor byte.toUByte().toULong()) * 0x100000001b3uL
          if (scenario == "fail-after-read") throw OrderBusyProblem(detail = "failed after reading")
        }.collect()
        .last()
        .await()
        .atMost(Duration.ofSeconds(5))
      return RestResponse.ok(UploadReceipt(state.bytes.get(), checksum.toString(16)))
    } finally {
      state.active.decrementAndGet()
    }
  }
}
