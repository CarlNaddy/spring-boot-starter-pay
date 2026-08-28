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
package dev.payspring.core.processor.fake;

import dev.payspring.core.event.PayWebhookEvent;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Builds the signature-free JSON envelopes that {@link FakePaymentProcessor#parseWebhook}
 * understands, so a test can drive the webhook flow end to end without a real
 * provider.
 *
 * <p><strong>For local development and tests only — never wire this into a
 * production request path.</strong> The envelope carries no signature; anything
 * that can reach the endpoint can forge one.</p>
 *
 * <p>Envelope shape:</p>
 * <pre>{@code {"type": "SUBSCRIPTION_CANCELED", "id": "fake_evt_1", "data": {"id": "fake_sub_1"}}}</pre>
 */
public final class FakeWebhooks {

    private static final AtomicLong EVENT_SEQUENCE = new AtomicLong(0);

    private FakeWebhooks() {
    }

    /** A fresh, unique fake event id ({@code fake_evt_<n>}). */
    public static String newEventId() {
        return "fake_evt_" + EVENT_SEQUENCE.incrementAndGet();
    }

    /**
     * A webhook envelope for {@code type} referencing the object {@code objectId},
     * with a freshly generated event id.
     */
    public static String envelope(PayWebhookEvent.Type type, String objectId) {
        return envelope(type, objectId, newEventId());
    }

    /** As {@link #envelope(PayWebhookEvent.Type, String)} but with a caller-chosen event id (for replay tests). */
    public static String envelope(PayWebhookEvent.Type type, String objectId, String eventId) {
        return "{\"type\": \"" + type.name() + "\", \"id\": \"" + eventId
                + "\", \"data\": {\"id\": \"" + objectId + "\"}}";
    }
}
