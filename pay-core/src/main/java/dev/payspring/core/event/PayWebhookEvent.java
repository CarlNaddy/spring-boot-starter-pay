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
package dev.payspring.core.event;

import java.time.Instant;
import java.util.Map;

/**
 * A processor-agnostic representation of an inbound webhook, after signature
 * verification and parsing by the specific {@code PaymentProcessor} adapter.
 *
 * <p>{@code type} follows a normalized vocabulary (see {@link Type}) rather than
 * each processor's own event name strings, so app code listening to
 * {@link PaySubscriptionEvent} etc. never has to know whether the event
 * originated from Stripe's {@code customer.subscription.deleted} or Paddle's
 * {@code subscription_cancelled}.</p>
 */
public record PayWebhookEvent(
        String processor,
        String processorEventId,
        Type type,
        Instant occurredAt,
        Map<String, Object> rawData
) {
    public enum Type {
        CHARGE_SUCCEEDED,
        CHARGE_FAILED,
        CHARGE_REFUNDED,
        SUBSCRIPTION_CREATED,
        SUBSCRIPTION_UPDATED,
        SUBSCRIPTION_CANCELED,
        SUBSCRIPTION_TRIAL_WILL_END,
        PAYMENT_METHOD_UPDATED,
        UNKNOWN
    }
}
