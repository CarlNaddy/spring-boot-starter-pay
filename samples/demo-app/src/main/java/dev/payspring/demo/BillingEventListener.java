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
package dev.payspring.demo;

import dev.payspring.core.event.PayChargeEvent;
import dev.payspring.core.event.PayInvoiceEvent;
import dev.payspring.core.event.PayPaymentMethodEvent;
import dev.payspring.core.event.PayRawWebhookEvent;
import dev.payspring.core.event.PaySubscriptionEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * This is the entire integration surface a consuming app needs to react to
 * billing state changes -- no Stripe SDK types leak in here at all. Every
 * normalized domain event type is handled here so the sample demonstrates the
 * full catalogue.
 */
@Component
public class BillingEventListener {

    private static final Logger log = LoggerFactory.getLogger(BillingEventListener.class);

    @EventListener
    public void onCharge(PayChargeEvent event) {
        log.info("Charge {} -> {}", event.charge().getProcessorId(), event.type());
        // e.g. send a receipt email, credit account balance, etc.
    }

    @EventListener
    public void onSubscription(PaySubscriptionEvent event) {
        log.info("Subscription {} -> {}", event.subscription().getProcessorId(), event.type());
        // e.g. flip a feature flag, downgrade access on cancellation, etc.
    }

    @EventListener
    public void onInvoice(PayInvoiceEvent event) {
        log.info("Invoice {} -> {}", event.invoice().getProcessorId(), event.type());
        // e.g. dunning on INVOICE_PAYMENT_FAILED, archive a copy on INVOICE_PAID.
    }

    @EventListener
    public void onPaymentMethod(PayPaymentMethodEvent event) {
        log.info("Payment method {} -> {}", event.paymentMethod().getProcessorId(), event.type());
        // e.g. prompt for a new card when the default one is detached.
    }

    @EventListener
    public void onRawWebhook(PayRawWebhookEvent event) {
        log.info("Raw webhook {} from {} — normalized type {}",
                event.processorEventId(), event.processor(), event.rawType());
        // Fires for every delivery, including provider events with no typed mapping.
    }
}
