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
package dev.payspring.stripe;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.stripe.model.Event;
import com.stripe.model.HasId;
import dev.payspring.core.event.PayWebhookEvent;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Maps the full Stripe webhook catalog (SPEC §4.4) onto the normalized
 * {@link PayWebhookEvent.Type} vocabulary plus the object id(s) the dispatcher
 * needs to resolve local rows.
 *
 * <h2>Object-id extraction</h2>
 * <p>The pinned SDK may be unable to type-deserialize an event produced by a
 * newer Stripe API version. Extraction therefore tries
 * {@code getDataObjectDeserializer().getObject()} first and falls back to reading
 * {@code id} (and, for {@code charge.*} / {@code invoice.*} / dispute events, the
 * {@code payment_intent} / {@code subscription} reference) straight out of the
 * raw event JSON, which is always present.</p>
 */
public class StripeEventMapper {

    private static final Logger log = LoggerFactory.getLogger(StripeEventMapper.class);

    /** Verify + map an inbound webhook into a fully-populated {@link PayWebhookEvent}. */
    public PayWebhookEvent toPayWebhookEvent(Event event) {
        Map<String, Object> data = new LinkedHashMap<>();
        PayWebhookEvent.Type type = classify(event, data);
        Instant occurredAt = event.getCreated() != null
                ? Instant.ofEpochSecond(event.getCreated())
                : Instant.now();
        return new PayWebhookEvent("stripe", event.getId(), type, occurredAt, data);
    }

    private PayWebhookEvent.Type classify(Event event, Map<String, Object> data) {
        String stripeType = event.getType();
        if (stripeType == null) {
            return PayWebhookEvent.Type.UNKNOWN;
        }
        switch (stripeType) {
            case "customer.created":
            case "customer.updated":
                put(data, PayWebhookEvent.CUSTOMER_ID, objectId(event));
                return PayWebhookEvent.Type.CUSTOMER_UPDATED;
            case "customer.deleted":
                put(data, PayWebhookEvent.CUSTOMER_ID, objectId(event));
                return PayWebhookEvent.Type.CUSTOMER_DELETED;
            case "payment_method.attached":
                put(data, PayWebhookEvent.PAYMENT_METHOD_ID, objectId(event));
                return PayWebhookEvent.Type.PAYMENT_METHOD_ATTACHED;
            case "payment_method.detached":
                put(data, PayWebhookEvent.PAYMENT_METHOD_ID, objectId(event));
                return PayWebhookEvent.Type.PAYMENT_METHOD_DETACHED;
            case "payment_method.updated":
            case "payment_method.automatically_updated":
                put(data, PayWebhookEvent.PAYMENT_METHOD_ID, objectId(event));
                return PayWebhookEvent.Type.PAYMENT_METHOD_UPDATED;
            case "payment_intent.succeeded":
                put(data, PayWebhookEvent.CHARGE_ID, objectId(event));
                return PayWebhookEvent.Type.CHARGE_SUCCEEDED;
            case "payment_intent.payment_failed":
                put(data, PayWebhookEvent.CHARGE_ID, objectId(event));
                return PayWebhookEvent.Type.CHARGE_FAILED;
            case "payment_intent.requires_action":
                // No normalized type for an incomplete authentication step; the
                // raw event is still delivered and carries the PaymentIntent id.
                put(data, PayWebhookEvent.CHARGE_ID, objectId(event));
                return PayWebhookEvent.Type.UNKNOWN;
            case "charge.refunded":
                // The dispatcher resolves PayCharge by the PaymentIntent id.
                put(data, PayWebhookEvent.CHARGE_ID, firstNonNull(rawField(event, "payment_intent"), objectId(event)));
                return PayWebhookEvent.Type.CHARGE_REFUNDED;
            case "charge.dispute.created":
                put(data, PayWebhookEvent.CHARGE_ID, firstNonNull(rawField(event, "payment_intent"), rawField(event, "charge")));
                return PayWebhookEvent.Type.CHARGE_DISPUTE_CREATED;
            case "customer.subscription.created":
                put(data, PayWebhookEvent.SUBSCRIPTION_ID, objectId(event));
                return PayWebhookEvent.Type.SUBSCRIPTION_CREATED;
            case "customer.subscription.updated":
                put(data, PayWebhookEvent.SUBSCRIPTION_ID, objectId(event));
                return PayWebhookEvent.Type.SUBSCRIPTION_UPDATED;
            case "customer.subscription.deleted":
                put(data, PayWebhookEvent.SUBSCRIPTION_ID, objectId(event));
                return PayWebhookEvent.Type.SUBSCRIPTION_CANCELED;
            case "customer.subscription.trial_will_end":
                put(data, PayWebhookEvent.SUBSCRIPTION_ID, objectId(event));
                return PayWebhookEvent.Type.SUBSCRIPTION_TRIAL_WILL_END;
            case "invoice.paid":
                put(data, PayWebhookEvent.INVOICE_ID, objectId(event));
                put(data, PayWebhookEvent.SUBSCRIPTION_ID, rawField(event, "subscription"));
                return PayWebhookEvent.Type.INVOICE_PAID;
            case "invoice.payment_failed":
                put(data, PayWebhookEvent.INVOICE_ID, objectId(event));
                put(data, PayWebhookEvent.SUBSCRIPTION_ID, rawField(event, "subscription"));
                return PayWebhookEvent.Type.INVOICE_PAYMENT_FAILED;
            case "invoice.finalized":
                put(data, PayWebhookEvent.INVOICE_ID, objectId(event));
                put(data, PayWebhookEvent.SUBSCRIPTION_ID, rawField(event, "subscription"));
                return PayWebhookEvent.Type.INVOICE_FINALIZED;
            case "checkout.session.completed":
                put(data, PayWebhookEvent.CHECKOUT_SESSION_ID, objectId(event));
                put(data, PayWebhookEvent.SUBSCRIPTION_ID, rawField(event, "subscription"));
                put(data, PayWebhookEvent.CHARGE_ID, rawField(event, "payment_intent"));
                put(data, PayWebhookEvent.PAYMENT_METHOD_ID, rawField(event, "setup_intent"));
                put(data, PayWebhookEvent.CUSTOMER_ID, rawField(event, "customer"));
                return PayWebhookEvent.Type.CHECKOUT_COMPLETED;
            case "checkout.session.async_payment_succeeded":
                put(data, PayWebhookEvent.CHECKOUT_SESSION_ID, objectId(event));
                put(data, PayWebhookEvent.CHARGE_ID, rawField(event, "payment_intent"));
                return PayWebhookEvent.Type.CHARGE_SUCCEEDED;
            case "checkout.session.async_payment_failed":
                put(data, PayWebhookEvent.CHECKOUT_SESSION_ID, objectId(event));
                put(data, PayWebhookEvent.CHARGE_ID, rawField(event, "payment_intent"));
                return PayWebhookEvent.Type.CHARGE_FAILED;
            default:
                log.debug("Unmapped Stripe event type: {}", stripeType);
                return PayWebhookEvent.Type.UNKNOWN;
        }
    }

    /** Typed deserializer first (SPEC), raw JSON {@code id} as the fallback. */
    private String objectId(Event event) {
        try {
            String typed = event.getDataObjectDeserializer().getObject()
                    .filter(HasId.class::isInstance)
                    .map(o -> ((HasId) o).getId())
                    .orElse(null);
            if (typed != null) {
                return typed;
            }
        } catch (RuntimeException e) {
            log.debug("Typed webhook deserialization failed for {}, falling back to raw JSON", event.getType());
        }
        return rawField(event, "id");
    }

    private String rawField(Event event, String field) {
        try {
            String rawJson = event.getDataObjectDeserializer().getRawJson();
            if (rawJson == null || rawJson.isBlank()) {
                return null;
            }
            JsonObject json = JsonParser.parseString(rawJson).getAsJsonObject();
            if (json.has(field) && !json.get(field).isJsonNull()) {
                return json.get(field).getAsString();
            }
        } catch (RuntimeException e) {
            log.debug("Could not read '{}' from raw webhook JSON for {}", field, event.getType());
        }
        return null;
    }

    private static void put(Map<String, Object> data, String key, String value) {
        if (value != null) {
            data.put(key, value);
        }
    }

    private static String firstNonNull(String a, String b) {
        return a != null ? a : b;
    }
}
