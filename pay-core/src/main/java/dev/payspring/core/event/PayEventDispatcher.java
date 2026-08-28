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

import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Turns a verified, normalized {@link PayWebhookEvent} into Spring
 * {@link org.springframework.context.ApplicationEvent}s that host code can
 * {@code @EventListener} for, without knowing anything about webhooks or
 * processors.
 *
 * <p>Every call publishes a {@link PayRawWebhookEvent} first (so apps can react
 * to events we do not model), then — for a known {@link PayWebhookEvent.Type} —
 * exactly one typed event ({@link PayChargeEvent}, {@link PaySubscriptionEvent},
 * {@link PayInvoiceEvent}, {@link PayPaymentMethodEvent}). If the referenced
 * local row is missing it logs a warning and publishes no typed event — creating
 * the row is the state-synchronizer's job, not the dispatcher's.</p>
 *
 * <p>Registered as a bean by {@code PayAutoConfiguration}; {@code pay-core}
 * packages are not component-scanned by host apps.</p>
 */
public class PayEventDispatcher {

    private static final Logger log = LoggerFactory.getLogger(PayEventDispatcher.class);

    private final PayChargeRepository chargeRepository;
    private final PaySubscriptionRepository subscriptionRepository;
    private final PayInvoiceRepository invoiceRepository;
    private final PayPaymentMethodRepository paymentMethodRepository;
    private final ApplicationEventPublisher publisher;

    public PayEventDispatcher(PayChargeRepository chargeRepository,
            PaySubscriptionRepository subscriptionRepository,
            PayInvoiceRepository invoiceRepository,
            PayPaymentMethodRepository paymentMethodRepository,
            ApplicationEventPublisher publisher) {
        this.chargeRepository = chargeRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.publisher = publisher;
    }

    @Transactional
    public void dispatch(PayWebhookEvent event, String rawPayloadJson) {
        publisher.publishEvent(new PayRawWebhookEvent(
                this, event.processor(), event.processorEventId(),
                event.type().name(), rawPayloadJson, event.occurredAt()));

        switch (event.type()) {
            case CHARGE_SUCCEEDED, CHARGE_FAILED, CHARGE_REFUNDED, CHARGE_DISPUTE_CREATED ->
                dispatchCharge(event);
            case SUBSCRIPTION_CREATED, SUBSCRIPTION_UPDATED, SUBSCRIPTION_CANCELED,
                    SUBSCRIPTION_TRIAL_WILL_END ->
                dispatchSubscription(event);
            case INVOICE_PAID, INVOICE_PAYMENT_FAILED, INVOICE_FINALIZED ->
                dispatchInvoice(event);
            case PAYMENT_METHOD_ATTACHED, PAYMENT_METHOD_DETACHED, PAYMENT_METHOD_UPDATED ->
                dispatchPaymentMethod(event);
            case CHECKOUT_COMPLETED, CUSTOMER_UPDATED, CUSTOMER_DELETED, UNKNOWN ->
                log.debug("No typed event for {} from {}", event.type(), event.processor());
        }
    }

    private void dispatchCharge(PayWebhookEvent event) {
        String id = event.id(PayWebhookEvent.CHARGE_ID);
        chargeRepository.findByProcessorId(id).ifPresentOrElse(
                charge -> publisher.publishEvent(new PayChargeEvent(this, charge, event.type())),
                () -> log.warn("{} webhook for unknown charge {}", event.type(), id));
    }

    private void dispatchSubscription(PayWebhookEvent event) {
        String id = event.id(PayWebhookEvent.SUBSCRIPTION_ID);
        subscriptionRepository.findByProcessorId(id).ifPresentOrElse(
                sub -> publisher.publishEvent(new PaySubscriptionEvent(this, sub, event.type())),
                () -> log.warn("{} webhook for unknown subscription {}", event.type(), id));
    }

    private void dispatchInvoice(PayWebhookEvent event) {
        String id = event.id(PayWebhookEvent.INVOICE_ID);
        invoiceRepository.findByProcessorId(id).ifPresentOrElse(
                invoice -> publisher.publishEvent(new PayInvoiceEvent(this, invoice, event.type())),
                () -> log.warn("{} webhook for unknown invoice {}", event.type(), id));
    }

    private void dispatchPaymentMethod(PayWebhookEvent event) {
        String id = event.id(PayWebhookEvent.PAYMENT_METHOD_ID);
        paymentMethodRepository.findByProcessorId(id).ifPresentOrElse(
                pm -> publisher.publishEvent(new PayPaymentMethodEvent(this, pm, event.type())),
                () -> log.warn("{} webhook for unknown payment method {}", event.type(), id));
    }
}
