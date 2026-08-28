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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.exception.PayCardDeclinedException;
import dev.payspring.core.exception.PayProcessorException;
import dev.payspring.core.model.ChargeParams;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.model.PayPaymentMethod;
import dev.payspring.core.model.PayPrice;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.PaySubscription.SubscriptionStatus;
import dev.payspring.core.model.RefundParams;
import dev.payspring.core.model.SubscriptionParams;
import dev.payspring.core.processor.SetupIntentResult;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FakePaymentProcessorTest {

    private InMemoryRepositories repos;
    private FakePaymentProcessor processor;

    @BeforeEach
    void setUp() {
        repos = new InMemoryRepositories();
        processor = repos.processor();
    }

    private PayCustomer customer() {
        return processor.findOrCreateCustomer(new CustomerParams("User", "1", "u@example.com", "User One"));
    }

    @Test
    void nameIsFake() {
        assertThat(processor.name()).isEqualTo("fake");
    }

    @Test
    void fullLifecycleRunsWithNoNetwork() {
        PayCustomer customer = customer();
        assertThat(customer.getProcessor()).isEqualTo("fake");
        assertThat(customer.getProcessorId()).isEqualTo("fake_cus_1");

        PaySubscription sub = processor.subscribe(customer,
                new SubscriptionParams("default", "price_basic", 14, null, null));
        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.TRIALING);
        assertThat(sub.getTrialEndsAt()).isNotNull();
        assertThat(sub.getCurrentPeriodEnd()).isNotNull();

        PaySubscription swapped = processor.swapPlan(sub, "price_pro");
        assertThat(swapped.getPriceId()).isEqualTo("price_pro");

        PaySubscription pending = processor.cancelSubscription(swapped, true);
        assertThat(pending.isCancelAtPeriodEnd()).isTrue();
        assertThat(pending.getStatus()).isEqualTo(SubscriptionStatus.TRIALING);

        assertThat(repos.subscriptionRows).hasSize(1);
        assertThat(repos.subscriptionRows.get(0).getPriceId()).isEqualTo("price_pro");
    }

    @Test
    void idsAreDeterministicAcrossAFreshInstance() {
        PayCustomer first = processor.createCustomer(new CustomerParams("User", "1", null, null));
        PayCustomer second = processor.createCustomer(new CustomerParams("User", "2", null, null));

        assertThat(first.getProcessorId()).isEqualTo("fake_cus_1");
        assertThat(second.getProcessorId()).isEqualTo("fake_cus_2");
    }

    @Test
    void findOrCreateCustomerReusesTheRow() {
        PayCustomer a = customer();
        PayCustomer b = customer();
        assertThat(b.getProcessorId()).isEqualTo(a.getProcessorId());
        assertThat(repos.customerRows).hasSize(1);
    }

    @Test
    void updateCustomerAppliesNonNullFields() {
        PayCustomer customer = processor.createCustomer(new CustomerParams("User", "1", "old@example.com", "Old"));

        PayCustomer updated = processor.updateCustomer(customer,
                new CustomerParams("User", "1", "new@example.com", null));

        assertThat(updated.getEmail()).isEqualTo("new@example.com");
        assertThat(updated.getName()).isEqualTo("Old");
    }

    @Test
    void declineAmountThrowsAndPersistsNothing() {
        PayCustomer customer = customer();

        assertThatExceptionOfType(PayCardDeclinedException.class).isThrownBy(() ->
                processor.charge(customer, new ChargeParams(
                        Money.of(FakePaymentProcessor.DECLINE_AMOUNT, "USD"), null, null, false)));

        assertThat(repos.chargeRows).isEmpty();
    }

    @Test
    void actionRequiredAmountReturnsRequiresActionWithClientSecret() {
        PayCustomer customer = customer();

        PayCharge charge = processor.charge(customer, new ChargeParams(
                Money.of(FakePaymentProcessor.ACTION_REQUIRED_AMOUNT, "USD"), null, null, false));

        assertThat(charge.getStatus()).isEqualTo(PayCharge.ChargeStatus.REQUIRES_ACTION);
        assertThat(charge.getClientSecret()).isNotNull();
    }

    @Test
    void ordinaryChargeSucceedsAndCanBeRefunded() {
        PayCustomer customer = customer();
        PayCharge charge = processor.charge(customer,
                new ChargeParams(Money.of(2500, "USD"), "Order 1", null, false));
        assertThat(charge.getStatus()).isEqualTo(PayCharge.ChargeStatus.SUCCEEDED);
        assertThat(charge.getCardLast4()).isEqualTo("4242");

        PayCharge partial = processor.refund(charge, new RefundParams(Money.of(500, "USD"), null));
        assertThat(partial.getStatus()).isEqualTo(PayCharge.ChargeStatus.PARTIALLY_REFUNDED);

        PayCharge full = processor.refund(partial, RefundParams.full());
        assertThat(full.getStatus()).isEqualTo(PayCharge.ChargeStatus.REFUNDED);
        assertThat(full.getAmountRefunded()).isEqualTo(Money.of(2500, "USD"));
    }

    @Test
    void subscriptionStateTransitions() {
        PayCustomer customer = customer();
        PaySubscription sub = processor.subscribe(customer, new SubscriptionParams("default", "price_basic"));
        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);

        assertThat(processor.pause(sub).getStatus()).isEqualTo(SubscriptionStatus.PAUSED);
        assertThat(processor.unpause(sub).getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(processor.changeQuantity(sub, 4).getQuantity()).isEqualTo(4);

        PaySubscription pendingCancel = processor.cancelSubscription(sub, true);
        assertThat(processor.resume(pendingCancel).isCancelAtPeriodEnd()).isFalse();

        PaySubscription canceled = processor.cancelSubscription(sub, false);
        assertThat(canceled.getStatus()).isEqualTo(SubscriptionStatus.CANCELED);
        assertThat(canceled.getEndedAt()).isNotNull();

        assertThatExceptionOfType(PayProcessorException.class)
                .isThrownBy(() -> processor.resume(canceled))
                .satisfies(e -> assertThat(e.getRawCode()).isEqualTo("subscription_ended"));
    }

    @Test
    void setupIntentResultIsDeterministicAndPaired() {
        SetupIntentResult result = processor.createSetupIntent(customer());

        assertThat(result.processorId()).matches("fake_seti_\\d+");
        assertThat(result.clientSecret()).isEqualTo("fake_seti_secret_" + tail(result.processorId()));
    }

    @Test
    void syncPriceReturnsADefaultThenTheRegisteredEntry() {
        PayPrice fallback = processor.syncPrice("price_unknown");
        assertThat(fallback.getUnitAmount()).isEqualTo(Money.of(1000, "USD"));
        assertThat(fallback.getInterval()).isEqualTo(PayPrice.PriceInterval.MONTH);
        assertThat(fallback.getProcessor()).isEqualTo("fake");

        processor.registerPrice("price_pro", Money.of(4900, "EUR"), PayPrice.PriceInterval.YEAR);
        PayPrice registered = processor.syncPrice("price_pro");
        assertThat(registered.getUnitAmount()).isEqualTo(Money.of(4900, "EUR"));
        assertThat(registered.getInterval()).isEqualTo(PayPrice.PriceInterval.YEAR);
    }

    @Test
    void retrievePaymentMethodCreatesAVisaCardForTheSoleCustomer() {
        customer();

        PayPaymentMethod pm = processor.retrievePaymentMethod("fake_pm_1");

        assertThat(pm.getBrand()).isEqualTo("visa");
        assertThat(pm.getLast4()).isEqualTo("4242");
        assertThat(pm.getType()).isEqualTo(PayPaymentMethod.PaymentMethodType.CARD);
        assertThat(processor.retrievePaymentMethod("fake_pm_1")).isSameAs(pm);
    }

    @Test
    void listInvoicesCreatesOneThenReturnsTheSame() {
        PayCustomer customer = customer();

        List<PayInvoice> first = processor.listInvoices(customer);
        assertThat(first).singleElement().satisfies(inv -> {
            assertThat(inv.getStatus()).isEqualTo("paid");
            assertThat(inv.getAmountPaid()).isEqualTo(Money.of(1000, "USD"));
        });

        assertThat(processor.listInvoices(customer)).hasSize(1);
    }

    @Test
    void checkoutAndPortalSessionsReturnDeterministicStubUrls() {
        PayCustomer customer = customer();

        var checkout = processor.createCheckoutSession(customer,
                dev.payspring.core.model.CheckoutParams.subscription("price_x", "s", "c"));
        assertThat(checkout.mode()).isEqualTo(dev.payspring.core.model.CheckoutMode.SUBSCRIPTION);
        assertThat(checkout.paymentStatus()).isEqualTo("unpaid");
        assertThat(checkout.url()).isEqualTo("/pay/fake/checkout/" + checkout.id());

        var portal = processor.createBillingPortalSession(customer, null);
        assertThat(portal.url()).isEqualTo("/pay/fake/portal/" + portal.id());
    }

    @Test
    void parseWebhookReadsAFakeWebhooksEnvelope() {
        String eventId = FakeWebhooks.newEventId();
        String body = FakeWebhooks.envelope(PayWebhookEvent.Type.SUBSCRIPTION_CANCELED, "fake_sub_9", eventId);

        PayWebhookEvent event = processor.parseWebhook(body, "ignored-signature");

        assertThat(event.processor()).isEqualTo("fake");
        assertThat(event.processorEventId()).isEqualTo(eventId);
        assertThat(event.type()).isEqualTo(PayWebhookEvent.Type.SUBSCRIPTION_CANCELED);
        assertThat(event.id(PayWebhookEvent.SUBSCRIPTION_ID)).isEqualTo("fake_sub_9");
    }

    @Test
    void parseWebhookMapsUnknownTypeToUnknown() {
        String body = "{\"type\": \"NOT_A_REAL_TYPE\", \"id\": \"fake_evt_x\", \"data\": {\"id\": \"z\"}}";

        assertThat(processor.parseWebhook(body, null).type()).isEqualTo(PayWebhookEvent.Type.UNKNOWN);
    }

    @Test
    void parseWebhookRoutesIdByTypeFamily() {
        assertThat(processor.parseWebhook(
                FakeWebhooks.envelope(PayWebhookEvent.Type.CHARGE_SUCCEEDED, "fake_pi_3"), null)
                .id(PayWebhookEvent.CHARGE_ID)).isEqualTo("fake_pi_3");
        assertThat(processor.parseWebhook(
                FakeWebhooks.envelope(PayWebhookEvent.Type.INVOICE_PAID, "fake_in_3"), null)
                .id(PayWebhookEvent.INVOICE_ID)).isEqualTo("fake_in_3");
        assertThat(processor.parseWebhook(
                FakeWebhooks.envelope(PayWebhookEvent.Type.PAYMENT_METHOD_ATTACHED, "fake_pm_3"), null)
                .id(PayWebhookEvent.PAYMENT_METHOD_ID)).isEqualTo("fake_pm_3");
        assertThat(processor.parseWebhook(
                FakeWebhooks.envelope(PayWebhookEvent.Type.CUSTOMER_UPDATED, "fake_cus_3"), null)
                .id(PayWebhookEvent.CUSTOMER_ID)).isEqualTo("fake_cus_3");
    }

    private static String tail(String id) {
        return id.substring(id.lastIndexOf('_') + 1);
    }
}
