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
import io.test.quarkus.behavior.CountsAPI
import io.test.quarkus.behavior.EventsAPI
import io.test.quarkus.behavior.ItemCount
import io.test.quarkus.behavior.OrderCancelled
import io.test.quarkus.behavior.OrderChange
import io.test.quarkus.behavior.OrderPlaced
import io.test.quarkus.behavior.OrdersAPI
import io.test.quarkus.behavior.ProjectEvent
import io.test.quarkus.behavior.RevisionsAPI
import io.test.quarkus.behavior.StockRevision
import jakarta.inject.Singleton

/** Publishes distinguishable records so the HTTP client can verify order and request binding. */
@Singleton
class BehaviorFeeds :
  CountsAPI,
  RevisionsAPI,
  EventsAPI,
  OrdersAPI {
  override fun watchOrderChanges(): Multi<OrderChange> =
    Multi.createFrom().items(OrderPlaced("order.placed", 19, 4), OrderCancelled("order.cancelled", 19, "duplicate\n発送"))

  override fun watchItemCounts(): Multi<ItemCount> = Multi.createFrom().items(ItemCount(7), ItemCount(12))

  override fun watchRevisions(): Multi<StockRevision> =
    Multi.createFrom().items(StockRevision("before"), StockRevision("after"))

  override fun streamProjectEvents(
    subscriberId: String,
    lastEventID: String?,
  ): Multi<ProjectEvent> = Multi.createFrom().items(ProjectEvent(subscriberId), ProjectEvent(lastEventID ?: "initial"))
}
