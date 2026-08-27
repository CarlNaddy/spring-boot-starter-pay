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
package dev.payspring.core.model;

import static org.assertj.core.api.Assertions.assertThat;

import dev.payspring.core.model.PayCharge.ChargeStatus;
import dev.payspring.core.model.PayPaymentMethod.PaymentMethodType;
import dev.payspring.core.model.PayPrice.PriceInterval;
import dev.payspring.core.model.PaySubscription.SubscriptionStatus;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EntitiesTest {

    private final PayCustomer customer = new PayCustomer("User", "42", "stripe", "cus_1");

    @Test
    void payCustomer() {
        customer.setEmail("a@b.com");
        customer.setName("Ada");
        customer.setCurrency("USD");
        customer.setDefaultPaymentMethodId("pm_1");
        customer.setMetadata(Map.of("plan", "pro"));
        customer.setLastEventAt(Instant.EPOCH);

        assertThat(customer.getOwnerType()).isEqualTo("User");
        assertThat(customer.getOwnerId()).isEqualTo("42");
        assertThat(customer.getProcessor()).isEqualTo("stripe");
        assertThat(customer.getProcessorId()).isEqualTo("cus_1");
        assertThat(customer.getEmail()).isEqualTo("a@b.com");
        assertThat(customer.getName()).isEqualTo("Ada");
        assertThat(customer.getCurrency()).isEqualTo("USD");
        assertThat(customer.getDefaultPaymentMethodId()).isEqualTo("pm_1");
        assertThat(customer.getMetadata()).containsEntry("plan", "pro");
        assertThat(customer.getLastEventAt()).isEqualTo(Instant.EPOCH);
        assertThat(customer.getCreatedAt()).isNotNull();
        assertThat(customer.getId()).isNull();

        customer.setMetadata(null);
        assertThat(customer.getMetadata()).isEmpty();
    }

    @Test
    void entityEqualityIsIdentityWhileUnsaved() {
        PayCustomer other = new PayCustomer("User", "42", "stripe", "cus_1");
        assertThat(customer).isEqualTo(customer).isNotEqualTo(other).isNotEqualTo("x");
        assertThat(customer.hashCode()).isEqualTo(other.hashCode());
    }

    @Test
    void payChargeRefundTransitions() {
        PayCharge charge = new PayCharge(customer, "pi_1", Money.of(1000, "USD"), ChargeStatus.SUCCEEDED);
        charge.applyRefund(Money.of(400, "USD"));
        assertThat(charge.getStatus()).isEqualTo(ChargeStatus.PARTIALLY_REFUNDED);
        assertThat(charge.getAmountRefunded()).isEqualTo(Money.of(400, "USD"));

        charge.applyRefund(Money.of(600, "USD"));
        assertThat(charge.getStatus()).isEqualTo(ChargeStatus.REFUNDED);
        assertThat(charge.getAmount()).isEqualTo(Money.of(1000, "USD"));
    }

    @Test
    void payChargeAccessors() {
        PayCharge charge = new PayCharge(customer, "pi_2", Money.of(500, "USD"), ChargeStatus.REQUIRES_ACTION);
        charge.setStatus(ChargeStatus.FAILED);
        charge.setFailureCode("card_declined");
        charge.setFailureMessage("Your card was declined.");
        charge.setClientSecret("pi_2_secret");
        charge.setCardBrand("visa");
        charge.setCardLast4("4242");
        charge.setCardExpMonth(12);
        charge.setCardExpYear(2030);
        charge.setMetadata(Map.of("k", "v"));
        charge.setLastEventAt(Instant.EPOCH);
        PayPaymentMethod pm = new PayPaymentMethod(customer, "stripe", "pm_9", PaymentMethodType.CARD);
        charge.setPaymentMethod(pm);

        assertThat(charge.getStatus()).isEqualTo(ChargeStatus.FAILED);
        assertThat(charge.getFailureCode()).isEqualTo("card_declined");
        assertThat(charge.getFailureMessage()).isEqualTo("Your card was declined.");
        assertThat(charge.getClientSecret()).isEqualTo("pi_2_secret");
        assertThat(charge.getCardBrand()).isEqualTo("visa");
        assertThat(charge.getCardLast4()).isEqualTo("4242");
        assertThat(charge.getCardExpMonth()).isEqualTo(12);
        assertThat(charge.getCardExpYear()).isEqualTo(2030);
        assertThat(charge.getMetadata()).containsEntry("k", "v");
        assertThat(charge.getPaymentMethod()).isSameAs(pm);
        assertThat(charge.getProcessorId()).isEqualTo("pi_2");
        assertThat(charge.getCustomer()).isSameAs(customer);
        assertThat(charge.getLastEventAt()).isEqualTo(Instant.EPOCH);
        assertThat(charge.getCreatedAt()).isNotNull();
        charge.setMetadata(null);
        assertThat(charge.getMetadata()).isEmpty();
    }

    @Test
    void paySubscriptionDerivedState() {
        PaySubscription sub = new PaySubscription(customer, "sub_1", "price_1", "default", SubscriptionStatus.ACTIVE);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        assertThat(sub.active()).isTrue();
        assertThat(sub.canceled()).isFalse();
        assertThat(sub.onGracePeriod(now)).isFalse();

        sub.setCancelAtPeriodEnd(true);
        sub.setCurrentPeriodEnd(now.plusSeconds(3600));
        assertThat(sub.onGracePeriod(now)).isTrue();
        sub.setCurrentPeriodEnd(now.minusSeconds(1));
        assertThat(sub.onGracePeriod(now)).isFalse();

        sub.setStatus(SubscriptionStatus.TRIALING);
        sub.setTrialEndsAt(now.plusSeconds(10));
        assertThat(sub.onTrial(now)).isTrue();
        assertThat(sub.onTrial(now.plusSeconds(20))).isFalse();

        sub.setStatus(SubscriptionStatus.CANCELED);
        assertThat(sub.canceled()).isTrue();
        assertThat(sub.active()).isFalse();
    }

    @Test
    void paySubscriptionAccessors() {
        PaySubscription sub = new PaySubscription(customer, "sub_2", "price_2", "pro", SubscriptionStatus.INCOMPLETE);
        sub.setName("enterprise");
        sub.setPriceId("price_3");
        sub.setQuantity(5);
        sub.setCurrentPeriodStart(Instant.EPOCH);
        sub.setEndedAt(Instant.EPOCH);
        sub.setLastEventAt(Instant.EPOCH);

        assertThat(sub.getName()).isEqualTo("enterprise");
        assertThat(sub.getPriceId()).isEqualTo("price_3");
        assertThat(sub.getQuantity()).isEqualTo(5);
        assertThat(sub.getProcessorId()).isEqualTo("sub_2");
        assertThat(sub.getCustomer()).isSameAs(customer);
        assertThat(sub.getCurrentPeriodStart()).isEqualTo(Instant.EPOCH);
        assertThat(sub.getEndedAt()).isEqualTo(Instant.EPOCH);
        assertThat(sub.getLastEventAt()).isEqualTo(Instant.EPOCH);
        assertThat(sub.getTrialEndsAt()).isNull();
        assertThat(sub.getCreatedAt()).isNotNull();
        assertThat(sub.isCancelAtPeriodEnd()).isFalse();
    }

    @Test
    void payPaymentMethod() {
        PayPaymentMethod pm = new PayPaymentMethod(customer, "stripe", "pm_1", PaymentMethodType.CARD);
        pm.setType(PaymentMethodType.BANK_ACCOUNT);
        pm.setBrand("visa");
        pm.setLast4("4242");
        pm.setExpMonth(4);
        pm.setExpYear(2029);
        pm.setDefault(true);
        pm.setLastEventAt(Instant.EPOCH);

        assertThat(pm.getCustomer()).isSameAs(customer);
        assertThat(pm.getProcessor()).isEqualTo("stripe");
        assertThat(pm.getProcessorId()).isEqualTo("pm_1");
        assertThat(pm.getType()).isEqualTo(PaymentMethodType.BANK_ACCOUNT);
        assertThat(pm.getBrand()).isEqualTo("visa");
        assertThat(pm.getLast4()).isEqualTo("4242");
        assertThat(pm.getExpMonth()).isEqualTo(4);
        assertThat(pm.getExpYear()).isEqualTo(2029);
        assertThat(pm.isDefault()).isTrue();
        assertThat(pm.getLastEventAt()).isEqualTo(Instant.EPOCH);
        assertThat(pm.getCreatedAt()).isNotNull();
        assertThat(pm.getId()).isNull();
    }

    @Test
    void payInvoice() {
        PayInvoice inv = new PayInvoice(customer, "in_1", "open", Money.of(2000, "USD"), Money.of(0, "USD"));
        PaySubscription sub = new PaySubscription(customer, "sub_1", "price_1", "default", SubscriptionStatus.ACTIVE);
        inv.setSubscription(sub);
        inv.setStatus("paid");
        inv.setAmountDue(Money.of(2500, "USD"));
        inv.setAmountPaid(Money.of(2500, "USD"));
        inv.setHostedInvoiceUrl("https://pay/in_1");
        inv.setPeriodStart(Instant.EPOCH);
        inv.setPeriodEnd(Instant.EPOCH.plusSeconds(1));
        inv.setLastEventAt(Instant.EPOCH);

        assertThat(inv.getCustomer()).isSameAs(customer);
        assertThat(inv.getSubscription()).isSameAs(sub);
        assertThat(inv.getProcessorId()).isEqualTo("in_1");
        assertThat(inv.getStatus()).isEqualTo("paid");
        assertThat(inv.getAmountDue()).isEqualTo(Money.of(2500, "USD"));
        assertThat(inv.getAmountPaid()).isEqualTo(Money.of(2500, "USD"));
        assertThat(inv.getHostedInvoiceUrl()).isEqualTo("https://pay/in_1");
        assertThat(inv.getPeriodStart()).isEqualTo(Instant.EPOCH);
        assertThat(inv.getPeriodEnd()).isEqualTo(Instant.EPOCH.plusSeconds(1));
        assertThat(inv.getLastEventAt()).isEqualTo(Instant.EPOCH);
        assertThat(inv.getCreatedAt()).isNotNull();
    }

    @Test
    void payPrice() {
        PayPrice price = new PayPrice("stripe", "price_1", Money.of(1500, "USD"), PriceInterval.MONTH);
        price.setProductId("prod_1");
        price.setIntervalCount(3);
        price.setInterval(PriceInterval.YEAR);
        price.setNickname("Annual");
        price.setActive(false);
        price.setUnitAmount(Money.of(1200, "EUR"));
        price.setSyncedAt(Instant.EPOCH);

        assertThat(price.getProcessor()).isEqualTo("stripe");
        assertThat(price.getProcessorId()).isEqualTo("price_1");
        assertThat(price.getProductId()).isEqualTo("prod_1");
        assertThat(price.getIntervalCount()).isEqualTo(3);
        assertThat(price.getInterval()).isEqualTo(PriceInterval.YEAR);
        assertThat(price.getNickname()).isEqualTo("Annual");
        assertThat(price.isActive()).isFalse();
        assertThat(price.getUnitAmount()).isEqualTo(Money.of(1200, "EUR"));
        assertThat(price.getSyncedAt()).isEqualTo(Instant.EPOCH);
        assertThat(price.getId()).isNull();
    }

    @Test
    void payWebhookEventLog() {
        PayWebhookEventLog log = new PayWebhookEventLog("stripe", "evt_1", "charge.succeeded", "{}");
        assertThat(log.isProcessed()).isFalse();
        assertThat(log.getProcessedAt()).isNull();

        log.markProcessed(Instant.EPOCH);
        log.setSyncedAt(Instant.EPOCH.plusSeconds(1));

        assertThat(log.getProcessor()).isEqualTo("stripe");
        assertThat(log.getProcessorEventId()).isEqualTo("evt_1");
        assertThat(log.getType()).isEqualTo("charge.succeeded");
        assertThat(log.getPayload()).isEqualTo("{}");
        assertThat(log.isProcessed()).isTrue();
        assertThat(log.getProcessedAt()).isEqualTo(Instant.EPOCH);
        assertThat(log.getSyncedAt()).isEqualTo(Instant.EPOCH.plusSeconds(1));
        assertThat(log.getReceivedAt()).isNotNull();
        assertThat(log.getId()).isNull();
    }
}
