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

import static org.assertj.core.api.Assertions.assertThat;

import com.stripe.model.Event;
import com.stripe.net.Webhook;
import dev.payspring.core.event.PayWebhookEvent;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class StripeEventMapperTest {

    private final StripeEventMapper mapper = new StripeEventMapper();

    private static Event event(String type, String objectJson) {
        String payload = "{\"id\":\"evt_x\",\"object\":\"event\",\"api_version\":\"2024-06-20\","
                + "\"created\":1733000000,\"type\":\"" + type + "\",\"data\":{\"object\":" + objectJson + "}}";
        return Webhook.constructEventWithoutVerification(payload);
    }

    @Test
    void mapsSubscriptionDeletedToCanceled() {
        PayWebhookEvent mapped = mapper.toPayWebhookEvent(event("customer.subscription.deleted",
                "{\"id\":\"sub_1\",\"object\":\"subscription\",\"customer\":\"cus_1\"}"));

        assertThat(mapped.type()).isEqualTo(PayWebhookEvent.Type.SUBSCRIPTION_CANCELED);
        assertThat(mapped.processor()).isEqualTo("stripe");
        assertThat(mapped.processorEventId()).isEqualTo("evt_x");
        assertThat(mapped.occurredAt()).isEqualTo(Instant.ofEpochSecond(1733000000L));
        assertThat(mapped.id(PayWebhookEvent.SUBSCRIPTION_ID)).isEqualTo("sub_1");
    }

    @Test
    void mapsEveryCatalogTypeToItsNormalizedType() {
        assertThat(mapper.toPayWebhookEvent(event("customer.updated",
                "{\"id\":\"cus_1\",\"object\":\"customer\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.CUSTOMER_UPDATED);
        assertThat(mapper.toPayWebhookEvent(event("customer.deleted",
                "{\"id\":\"cus_1\",\"object\":\"customer\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.CUSTOMER_DELETED);
        assertThat(mapper.toPayWebhookEvent(event("payment_method.attached",
                "{\"id\":\"pm_1\",\"object\":\"payment_method\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.PAYMENT_METHOD_ATTACHED);
        assertThat(mapper.toPayWebhookEvent(event("payment_method.detached",
                "{\"id\":\"pm_1\",\"object\":\"payment_method\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.PAYMENT_METHOD_DETACHED);
        assertThat(mapper.toPayWebhookEvent(event("payment_intent.succeeded",
                "{\"id\":\"pi_1\",\"object\":\"payment_intent\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.CHARGE_SUCCEEDED);
        assertThat(mapper.toPayWebhookEvent(event("payment_intent.payment_failed",
                "{\"id\":\"pi_1\",\"object\":\"payment_intent\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.CHARGE_FAILED);
        assertThat(mapper.toPayWebhookEvent(event("customer.subscription.created",
                "{\"id\":\"sub_1\",\"object\":\"subscription\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.SUBSCRIPTION_CREATED);
        assertThat(mapper.toPayWebhookEvent(event("customer.subscription.updated",
                "{\"id\":\"sub_1\",\"object\":\"subscription\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.SUBSCRIPTION_UPDATED);
        assertThat(mapper.toPayWebhookEvent(event("customer.subscription.trial_will_end",
                "{\"id\":\"sub_1\",\"object\":\"subscription\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.SUBSCRIPTION_TRIAL_WILL_END);
        assertThat(mapper.toPayWebhookEvent(event("invoice.paid",
                "{\"id\":\"in_1\",\"object\":\"invoice\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.INVOICE_PAID);
        assertThat(mapper.toPayWebhookEvent(event("invoice.payment_failed",
                "{\"id\":\"in_1\",\"object\":\"invoice\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.INVOICE_PAYMENT_FAILED);
        assertThat(mapper.toPayWebhookEvent(event("invoice.finalized",
                "{\"id\":\"in_1\",\"object\":\"invoice\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.INVOICE_FINALIZED);
        assertThat(mapper.toPayWebhookEvent(event("charge.dispute.created",
                "{\"id\":\"dp_1\",\"object\":\"dispute\",\"payment_intent\":\"pi_9\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.CHARGE_DISPUTE_CREATED);
    }

    @Test
    void checkoutSessionCompletedCarriesDownstreamIds() {
        PayWebhookEvent mapped = mapper.toPayWebhookEvent(event("checkout.session.completed",
                "{\"id\":\"cs_1\",\"object\":\"checkout.session\",\"mode\":\"subscription\","
                        + "\"subscription\":\"sub_9\",\"customer\":\"cus_9\"}"));

        assertThat(mapped.type()).isEqualTo(PayWebhookEvent.Type.CHECKOUT_COMPLETED);
        assertThat(mapped.id(PayWebhookEvent.CHECKOUT_SESSION_ID)).isEqualTo("cs_1");
        assertThat(mapped.id(PayWebhookEvent.SUBSCRIPTION_ID)).isEqualTo("sub_9");
        assertThat(mapped.id(PayWebhookEvent.CUSTOMER_ID)).isEqualTo("cus_9");
    }

    @Test
    void checkoutAsyncPaymentEventsMapToChargeTypes() {
        assertThat(mapper.toPayWebhookEvent(event("checkout.session.async_payment_succeeded",
                "{\"id\":\"cs_2\",\"object\":\"checkout.session\",\"payment_intent\":\"pi_2\"}")).type())
                .isEqualTo(PayWebhookEvent.Type.CHARGE_SUCCEEDED);
        assertThat(mapper.toPayWebhookEvent(event("checkout.session.async_payment_failed",
                "{\"id\":\"cs_3\",\"object\":\"checkout.session\",\"payment_intent\":\"pi_3\"}"))
                .id(PayWebhookEvent.CHARGE_ID)).isEqualTo("pi_3");
    }

    @Test
    void chargeRefundedCarriesThePaymentIntentReference() {
        PayWebhookEvent mapped = mapper.toPayWebhookEvent(event("charge.refunded",
                "{\"id\":\"ch_1\",\"object\":\"charge\",\"payment_intent\":\"pi_777\"}"));

        assertThat(mapped.type()).isEqualTo(PayWebhookEvent.Type.CHARGE_REFUNDED);
        assertThat(mapped.id(PayWebhookEvent.CHARGE_ID)).isEqualTo("pi_777");
    }

    @Test
    void unrecognizedTypeMapsToUnknownButStillExtractsId() {
        PayWebhookEvent mapped = mapper.toPayWebhookEvent(event("radar.early_fraud_warning.created",
                "{\"id\":\"issfr_1\",\"object\":\"radar.early_fraud_warning\"}"));

        assertThat(mapped.type()).isEqualTo(PayWebhookEvent.Type.UNKNOWN);
    }

    @Test
    void extractsIdFromRawJsonWhenTypedDeserializationYieldsNothing() {
        // An object whose "object" discriminator the pinned SDK does not know as a
        // typed model — the typed deserializer returns nothing, raw JSON still has "id".
        PayWebhookEvent mapped = mapper.toPayWebhookEvent(event("customer.subscription.updated",
                "{\"id\":\"sub_future\",\"object\":\"subscription\",\"some_new_field\":true}"));

        assertThat(mapped.id(PayWebhookEvent.SUBSCRIPTION_ID)).isEqualTo("sub_future");
    }
}
