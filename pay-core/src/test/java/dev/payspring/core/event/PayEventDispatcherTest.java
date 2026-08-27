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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCharge.ChargeStatus;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.model.PayPaymentMethod;
import dev.payspring.core.model.PayPaymentMethod.PaymentMethodType;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.PaySubscription.SubscriptionStatus;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class PayEventDispatcherTest {

    @Mock PayChargeRepository charges;
    @Mock PaySubscriptionRepository subscriptions;
    @Mock PayInvoiceRepository invoices;
    @Mock PayPaymentMethodRepository paymentMethods;
    @Mock ApplicationEventPublisher publisher;

    PayEventDispatcher dispatcher;
    final PayCustomer customer = new PayCustomer("User", "1", "stripe", "cus_1");

    @BeforeEach
    void setUp() {
        dispatcher = new PayEventDispatcher(charges, subscriptions, invoices, paymentMethods, publisher);
    }

    private PayWebhookEvent event(PayWebhookEvent.Type type, String key, String id) {
        return new PayWebhookEvent("stripe", "evt_1", type, Instant.EPOCH,
                key == null ? Map.of() : Map.of(key, id));
    }

    private List<ApplicationEvent> published() {
        ArgumentCaptor<ApplicationEvent> captor = ArgumentCaptor.forClass(ApplicationEvent.class);
        verify(publisher, org.mockito.Mockito.atLeastOnce()).publishEvent(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void rawEventIsAlwaysPublishedFirst() {
        dispatcher.dispatch(event(PayWebhookEvent.Type.UNKNOWN, null, null), "{\"x\":1}");
        List<ApplicationEvent> events = published();
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).isInstanceOf(PayRawWebhookEvent.class);
        PayRawWebhookEvent raw = (PayRawWebhookEvent) events.get(0);
        assertThat(raw.processor()).isEqualTo("stripe");
        assertThat(raw.rawType()).isEqualTo("UNKNOWN");
        assertThat(raw.payloadJson()).isEqualTo("{\"x\":1}");
        assertThat(raw.occurredAt()).isEqualTo(Instant.EPOCH);
    }

    @Test
    void customerEventsPublishRawOnly() {
        dispatcher.dispatch(event(PayWebhookEvent.Type.CUSTOMER_UPDATED, PayWebhookEvent.CUSTOMER_ID, "cus_1"), "{}");
        assertThat(published()).singleElement().isInstanceOf(PayRawWebhookEvent.class);
    }

    @Test
    void chargeEventRoutesToTypedEvent() {
        PayCharge charge = new PayCharge(customer, "pi_1", Money.of(100, "USD"), ChargeStatus.SUCCEEDED);
        when(charges.findByProcessorId("pi_1")).thenReturn(Optional.of(charge));

        dispatcher.dispatch(event(PayWebhookEvent.Type.CHARGE_SUCCEEDED, PayWebhookEvent.CHARGE_ID, "pi_1"), "{}");

        List<ApplicationEvent> events = published();
        assertThat(events).hasSize(2);
        assertThat(events.get(1)).isInstanceOfSatisfying(PayChargeEvent.class, e -> {
            assertThat(e.charge()).isSameAs(charge);
            assertThat(e.type()).isEqualTo(PayWebhookEvent.Type.CHARGE_SUCCEEDED);
        });
    }

    @Test
    void subscriptionEventRoutesToTypedEvent() {
        PaySubscription sub = new PaySubscription(customer, "sub_1", "price_1", "default", SubscriptionStatus.ACTIVE);
        when(subscriptions.findByProcessorId("sub_1")).thenReturn(Optional.of(sub));

        dispatcher.dispatch(
                event(PayWebhookEvent.Type.SUBSCRIPTION_CANCELED, PayWebhookEvent.SUBSCRIPTION_ID, "sub_1"), "{}");

        assertThat(published().get(1)).isInstanceOfSatisfying(PaySubscriptionEvent.class,
                e -> assertThat(e.subscription()).isSameAs(sub));
    }

    @Test
    void invoiceEventRoutesToTypedEvent() {
        PayInvoice inv = new PayInvoice(customer, "in_1", "paid", Money.of(1, "USD"), Money.of(1, "USD"));
        when(invoices.findByProcessorId("in_1")).thenReturn(Optional.of(inv));

        dispatcher.dispatch(event(PayWebhookEvent.Type.INVOICE_PAID, PayWebhookEvent.INVOICE_ID, "in_1"), "{}");

        assertThat(published().get(1)).isInstanceOfSatisfying(PayInvoiceEvent.class,
                e -> assertThat(e.invoice()).isSameAs(inv));
    }

    @Test
    void paymentMethodEventRoutesToTypedEvent() {
        PayPaymentMethod pm = new PayPaymentMethod(customer, "stripe", "pm_1", PaymentMethodType.CARD);
        when(paymentMethods.findByProcessorId("pm_1")).thenReturn(Optional.of(pm));

        dispatcher.dispatch(
                event(PayWebhookEvent.Type.PAYMENT_METHOD_ATTACHED, PayWebhookEvent.PAYMENT_METHOD_ID, "pm_1"), "{}");

        assertThat(published().get(1)).isInstanceOfSatisfying(PayPaymentMethodEvent.class,
                e -> assertThat(e.paymentMethod()).isSameAs(pm));
    }

    @Test
    void missingEntityLogsAndPublishesNoTypedEvent() {
        when(subscriptions.findByProcessorId("sub_x")).thenReturn(Optional.empty());

        dispatcher.dispatch(
                event(PayWebhookEvent.Type.SUBSCRIPTION_UPDATED, PayWebhookEvent.SUBSCRIPTION_ID, "sub_x"), "{}");

        assertThat(published()).singleElement().isInstanceOf(PayRawWebhookEvent.class);
        verify(publisher, never()).publishEvent(any(PaySubscriptionEvent.class));
    }
}
