/*
 * Copyright 2026 Carl Naddy
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package dev.payspring.core.sync;

import dev.payspring.core.event.PayWebhookEvent;

/**
 * Mirrors processor state into the local tables on webhook receipt — the writer
 * half of the Rails Pay gem's {@code Model.sync(processor_object)} pattern.
 *
 * <p>The webhook flow calls {@link #sync(PayWebhookEvent)} on a verified,
 * non-duplicate event <em>before</em> the typed Spring event is published, so a
 * plan change, renewal, dunning transition, dispute, or dashboard cancellation
 * that happened outside an explicit API call still reaches
 * {@code PaySubscription} / {@code PayCharge} / {@code PayInvoice} /
 * {@code PayPaymentMethod} / {@code PayCustomer}.</p>
 *
 * <p>Implementations MUST be idempotent (a replayed event is a no-op) and
 * order-safe (an event older than the row's last sync is skipped, never applied).
 * A processor with no synchronizer falls back to {@link NoOpStateSynchronizer}
 * — dispatch-only, the pre-sync behaviour.</p>
 */
public interface PayStateSynchronizer {

    /** What {@link #sync(PayWebhookEvent)} did. */
    enum SyncOutcome {
        /** A new local row was inserted. */
        CREATED,
        /** An existing local row was updated (possibly to the same values). */
        UPDATED,
        /** The event was older than the row's last sync; nothing written. */
        SKIPPED_STALE,
        /** This event type maps to no local entity; nothing written. */
        SKIPPED_UNMAPPED,
        /** The entity the event refers to is not tracked locally; nothing written. */
        NOT_FOUND
    }

    /**
     * Idempotently upsert the local entity {@code event} describes.
     *
     * @throws RuntimeException if the authoritative object cannot be fetched or
     *     persisted — the caller turns this into a {@code 500} so the provider retries
     */
    SyncOutcome sync(PayWebhookEvent event);
}
