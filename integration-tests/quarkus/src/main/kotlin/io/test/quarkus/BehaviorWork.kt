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

import io.test.quarkus.behavior.BusyProblem
import io.test.quarkus.behavior.RefusedProblem
import io.test.quarkus.behavior.WorkAPI
import jakarta.inject.Singleton
import org.jboss.resteasy.reactive.RestResponse
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Records delegate attempts and interruptions behind the generated SmallRye interceptors. */
@Singleton
class BehaviorWork : WorkAPI {
  private val counts = ConcurrentHashMap<String, AtomicInteger>()

  private fun count(key: String) = counts.computeIfAbsent(key) { AtomicInteger() }

  override fun calls(key: String): RestResponse<Int> = RestResponse.ok(count(key).get())

  override fun retryWork(
    key: String,
    scenario: String,
  ): RestResponse<Int> {
    val attempts = count(key).incrementAndGet()
    if (scenario == "timeout") {
      if (attempts == 1) Thread.sleep(10_000)
      return RestResponse.ok(attempts)
    }
    if (scenario == "fast") return RestResponse.ok(attempts)
    if (scenario == "abort") throw RefusedProblem()
    if (scenario == "exhaust" || attempts < 3) throw BusyProblem(detail = "attempt $attempts")
    return RestResponse.ok(attempts)
  }

  override fun timedWork(
    key: String,
    scenario: String,
  ): RestResponse<Int> {
    val attempts = count(key).incrementAndGet()
    if (scenario == "slow") {
      try {
        Thread.sleep(10_000)
      } catch (interrupted: InterruptedException) {
        count("cancelled").incrementAndGet()
        throw interrupted
      }
    }
    return RestResponse.ok(attempts)
  }

  override fun limitedWork(key: String): RestResponse<Int> = RestResponse.ok(count(key).incrementAndGet())

  override fun independentQuota(key: String) = limitedWork(key)

  override fun disabledQuota(key: String) = limitedWork(key)

  override fun independentBreaker(key: String) = limitedWork(key)

  override fun quotaWork(key: String): RestResponse<Int> {
    count(key).incrementAndGet()
    throw BusyProblem()
  }

  override fun guardedWork(
    key: String,
    scenario: String,
  ): RestResponse<Int> {
    val attempts = count(key).incrementAndGet()
    if (scenario == "skip") throw RefusedProblem()
    if (scenario == "fail") throw BusyProblem()
    return RestResponse.ok(attempts)
  }
}
