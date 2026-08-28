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
 * <p>{@link Type} is a normalized vocabulary, so application code listening to
 * {@link PaySubscriptionEvent} etc. never has to know whether the event came from
 * Stripe's {@code customer.subscription.deleted} or Paddle's
 * {@code subscription_cancelled}. {@code rawData} carries the id(s) the dispatcher
 * needs to resolve local entities — use the {@code *_ID} key constants.</p>
 *
 * @param processor        processor key, e.g. {@code "stripe"}
 * @param processorEventId the provider's own event id (idempotency key)
 * @param type             normalized event type
 * @param occurredAt       when the provider created the event
 * @param rawData          extracted id(s), keyed by the constants on this type
 */
public record PayWebhookEvent(
        String processor,
        String processorEventId,
        Type type,
        Instant occurredAt,
        Map<String, Object> rawData) {

    public static final String CHARGE_ID = "chargeId";
    public static final String SUBSCRIPTION_ID = "subscriptionId";
    public static final String INVOICE_ID = "invoiceId";
    public static final String PAYMENT_METHOD_ID = "paymentMethodId";
    public static final String CUSTOMER_ID = "customerId";
    public static final String CHECKOUT_SESSION_ID = "checkoutSessionId";

    /** The normalized event vocabulary. */
    public enum Type {
        CHARGE_SUCCEEDED,
        CHARGE_FAILED,
        CHARGE_REFUNDED,
        CHARGE_DISPUTE_CREATED,
        PAYMENT_METHOD_ATTACHED,
        PAYMENT_METHOD_DETACHED,
        PAYMENT_METHOD_UPDATED,
        SUBSCRIPTION_CREATED,
        SUBSCRIPTION_UPDATED,
        SUBSCRIPTION_CANCELED,
        SUBSCRIPTION_TRIAL_WILL_END,
        INVOICE_PAID,
        INVOICE_PAYMENT_FAILED,
        INVOICE_FINALIZED,
        CHECKOUT_COMPLETED,
        CUSTOMER_UPDATED,
        CUSTOMER_DELETED,
        /** Any provider event we do not normalize; still delivered as {@link PayRawWebhookEvent}. */
        UNKNOWN
    }

    /** Convenience accessor for a string id in {@code rawData}. */
    public String id(String key) {
        Object v = rawData == null ? null : rawData.get(key);
        return v == null ? null : String.valueOf(v);
    }
}
