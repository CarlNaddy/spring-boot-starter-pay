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

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.event.PayWebhookEvent.Type;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayPaymentMethod;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.PaySubscription.SubscriptionStatus;
import dev.payspring.core.sync.PayStateSynchronizer.SyncOutcome;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StripeStateSynchronizerTest extends AbstractStripeWireMockTest {

    private StripeStateSynchronizer sync;
    private PayCustomer customer;

    @BeforeEach
    void seedSynchronizer() {
        sync = repos.synchronizer(client);
        customer = new PayCustomer("User", "42", "stripe", "cus_test123");
        repos.customers.save(customer);
    }

    private static PayWebhookEvent event(Type type, String idKey, String id, Instant occurredAt) {
        return new PayWebhookEvent("stripe", "evt_" + id, type, occurredAt,
                idKey == null ? Map.of() : Map.of(idKey, id));
    }

    @Test
    void subscriptionUpdatedPullsTheNewPriceAndPeriod() {
        PaySubscription existing = new PaySubscription(customer, "sub_test_1", "price_old",
                "default", SubscriptionStatus.ACTIVE);
        repos.subscriptions.save(existing);
        wireMock.stubFor(get(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_active_pro.json"))));

        SyncOutcome outcome = sync.sync(event(Type.SUBSCRIPTION_UPDATED,
                PayWebhookEvent.SUBSCRIPTION_ID, "sub_test_1", Instant.now()));

        assertThat(outcome).isEqualTo(SyncOutcome.UPDATED);
        assertThat(repos.subscriptionStore.get("sub_test_1").getPriceId()).isEqualTo("price_pro");
        assertThat(repos.subscriptionStore.get("sub_test_1").getLastEventAt()).isNotNull();
    }

    @Test
    void subscriptionCreatedInsertsARow() {
        wireMock.stubFor(get(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_trialing.json"))));

        SyncOutcome outcome = sync.sync(event(Type.SUBSCRIPTION_CREATED,
                PayWebhookEvent.SUBSCRIPTION_ID, "sub_test_1", Instant.now()));

        assertThat(outcome).isEqualTo(SyncOutcome.CREATED);
        assertThat(repos.subscriptionStore.get("sub_test_1").getStatus()).isEqualTo(SubscriptionStatus.TRIALING);
    }

    @Test
    void subscriptionDeletedCancelsWithEndedAt() {
        repos.subscriptions.save(new PaySubscription(customer, "sub_test_1", "price_pro",
                "default", SubscriptionStatus.ACTIVE));
        wireMock.stubFor(get(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_canceled.json"))));

        sync.sync(event(Type.SUBSCRIPTION_CANCELED, PayWebhookEvent.SUBSCRIPTION_ID, "sub_test_1", Instant.now()));

        PaySubscription row = repos.subscriptionStore.get("sub_test_1");
        assertThat(row.getStatus()).isEqualTo(SubscriptionStatus.CANCELED);
        assertThat(row.getEndedAt()).isNotNull();
    }

    @Test
    void chargeRefundedUpdatesAmountRefundedEvenWithoutAnApiRefundCall() {
        PayCharge charge = new PayCharge(customer, "pi_test_succeeded", Money.of(2000, "USD"),
                PayCharge.ChargeStatus.SUCCEEDED);
        repos.charges.save(charge);
        wireMock.stubFor(get(urlPathEqualTo("/v1/payment_intents/pi_test_succeeded"))
                .willReturn(okJson(fixture("payment_intent_refunded.json"))));

        SyncOutcome outcome = sync.sync(event(Type.CHARGE_REFUNDED,
                PayWebhookEvent.CHARGE_ID, "pi_test_succeeded", Instant.now()));

        assertThat(outcome).isEqualTo(SyncOutcome.UPDATED);
        PayCharge row = repos.chargeStore.get("pi_test_succeeded");
        assertThat(row.getStatus()).isEqualTo(PayCharge.ChargeStatus.REFUNDED);
        assertThat(row.getAmountRefunded()).isEqualTo(Money.of(2000, "USD"));
    }

    @Test
    void staleEventIsSkippedWithNoStripeCallAndNoWrite() {
        PaySubscription existing = new PaySubscription(customer, "sub_test_1", "price_old",
                "default", SubscriptionStatus.ACTIVE);
        existing.setLastEventAt(Instant.parse("2026-06-01T00:00:00Z"));
        repos.subscriptions.save(existing);

        SyncOutcome outcome = sync.sync(event(Type.SUBSCRIPTION_UPDATED, PayWebhookEvent.SUBSCRIPTION_ID,
                "sub_test_1", Instant.parse("2026-05-01T00:00:00Z")));

        assertThat(outcome).isEqualTo(SyncOutcome.SKIPPED_STALE);
        assertThat(repos.subscriptionStore.get("sub_test_1").getPriceId()).isEqualTo("price_old");
        wireMock.verify(0, getRequestedFor(urlPathEqualTo("/v1/subscriptions/sub_test_1")));
    }

    @Test
    void unknownCustomerYieldsNotFound() {
        wireMock.stubFor(get(urlPathEqualTo("/v1/subscriptions/sub_orphan"))
                .willReturn(okJson("{\"id\":\"sub_orphan\",\"object\":\"subscription\","
                        + "\"status\":\"active\",\"customer\":\"cus_not_local\",\"cancel_at_period_end\":false,"
                        + "\"items\":{\"object\":\"list\",\"data\":[{\"id\":\"si_1\",\"object\":\"subscription_item\","
                        + "\"price\":{\"id\":\"price_x\",\"object\":\"price\"}}]}}")));

        SyncOutcome outcome = sync.sync(event(Type.SUBSCRIPTION_UPDATED,
                PayWebhookEvent.SUBSCRIPTION_ID, "sub_orphan", Instant.now()));

        assertThat(outcome).isEqualTo(SyncOutcome.NOT_FOUND);
    }

    @Test
    void chargeEventWithNoIdIsUnmapped() {
        assertThat(sync.sync(event(Type.CHARGE_SUCCEEDED, null, "x", Instant.now())))
                .isEqualTo(SyncOutcome.SKIPPED_UNMAPPED);
    }

    @Test
    void paymentMethodDetachedRemovesTheLocalRow() {
        repos.paymentMethods.save(new PayPaymentMethod(customer, "stripe", "pm_1",
                PayPaymentMethod.PaymentMethodType.CARD));

        SyncOutcome outcome = sync.sync(event(Type.PAYMENT_METHOD_DETACHED,
                PayWebhookEvent.PAYMENT_METHOD_ID, "pm_1", Instant.now()));

        assertThat(outcome).isEqualTo(SyncOutcome.UPDATED);
        assertThat(repos.paymentMethodStore).doesNotContainKey("pm_1");
    }

    @Test
    void customerUpdatedRefreshesTheLocalRow() {
        customer.setEmail("old@example.com");
        repos.customers.save(customer);
        wireMock.stubFor(get(urlPathEqualTo("/v1/customers/cus_test123"))
                .willReturn(okJson(fixture("customer_create.json"))));

        SyncOutcome outcome = sync.sync(event(Type.CUSTOMER_UPDATED,
                PayWebhookEvent.CUSTOMER_ID, "cus_test123", Instant.now()));

        assertThat(outcome).isEqualTo(SyncOutcome.UPDATED);
        assertThat(repos.customerStore.get("cus_test123").getEmail()).isEqualTo("ada@example.com");
    }

    @Test
    void checkoutCompletedLinksTheNewSubscriptionToTheCustomer() {
        wireMock.stubFor(get(urlPathEqualTo("/v1/checkout/sessions/cs_done"))
                .willReturn(okJson(fixture("checkout_session_subscription.json"))));
        wireMock.stubFor(get(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_active_pro.json"))));

        SyncOutcome outcome = sync.sync(event(Type.CHECKOUT_COMPLETED,
                PayWebhookEvent.CHECKOUT_SESSION_ID, "cs_done", Instant.now()));

        assertThat(outcome).isEqualTo(SyncOutcome.CREATED);
        PaySubscription row = repos.subscriptionStore.get("sub_test_1");
        assertThat(row).isNotNull();
        assertThat(row.getCustomer().getProcessorId()).isEqualTo("cus_test123");
    }

    @Test
    void checkoutSetupCompletedStoresAndDefaultsThePaymentMethod() {
        wireMock.stubFor(get(urlPathEqualTo("/v1/checkout/sessions/cs_setup"))
                .willReturn(okJson(fixture("checkout_session_setup.json"))));
        wireMock.stubFor(get(urlPathEqualTo("/v1/setup_intents/seti_test_1"))
                .willReturn(okJson(fixture("setup_intent_with_pm.json"))));
        wireMock.stubFor(get(urlPathEqualTo("/v1/payment_methods/pm_test_1"))
                .willReturn(okJson(fixture("payment_method.json"))));

        sync.sync(event(Type.CHECKOUT_COMPLETED, PayWebhookEvent.CHECKOUT_SESSION_ID, "cs_setup", Instant.now()));

        assertThat(repos.paymentMethodStore.get("pm_test_1").isDefault()).isTrue();
        assertThat(repos.customerStore.get("cus_test123").getDefaultPaymentMethodId()).isEqualTo("pm_test_1");
    }

    @Test
    void customerDeletedFlagsButKeepsBillingHistory() {
        repos.charges.save(new PayCharge(customer, "pi_keep", Money.of(100, "USD"),
                PayCharge.ChargeStatus.SUCCEEDED));

        SyncOutcome outcome = sync.sync(event(Type.CUSTOMER_DELETED,
                PayWebhookEvent.CUSTOMER_ID, "cus_test123", Instant.now()));

        assertThat(outcome).isEqualTo(SyncOutcome.UPDATED);
        assertThat(repos.customerStore.get("cus_test123").getMetadata())
                .containsKey("processor_deleted_at");
        assertThat(repos.chargeStore).containsKey("pi_keep");
    }
}
