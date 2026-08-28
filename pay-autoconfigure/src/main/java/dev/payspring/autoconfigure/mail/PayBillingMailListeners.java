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
package dev.payspring.autoconfigure.mail;

import dev.payspring.core.event.PayChargeEvent;
import dev.payspring.core.event.PayInvoiceEvent;
import dev.payspring.core.event.PaySubscriptionEvent;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.mail.PayEmail;
import dev.payspring.mail.PayEmailSender;
import dev.payspring.mail.PayMailTemplates;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;

/**
 * Turns the payments domain events into billing emails via {@code pay-mail}:
 * receipt on charge success, refund notice on charge refund,
 * payment-action-required on a {@code REQUIRES_ACTION} charge or a failed invoice
 * payment (carrying the hosted link), trial-will-end on the matching
 * subscription event, and a subscription-renewal receipt on a renewal invoice.
 *
 * <p>Every send is guarded by {@link PayMailProperties} (master + per-type
 * switch) and the {@link PayBillingRecipientResolver}; a send that throws is
 * logged and swallowed so it never affects the webhook HTTP response.</p>
 */
public class PayBillingMailListeners {

    private static final Logger log = LoggerFactory.getLogger(PayBillingMailListeners.class);

    private final PayEmailSender sender;
    private final PayMailTemplates templates;
    private final PayMailProperties properties;
    private final PayBillingRecipientResolver recipients;
    private final String businessName;

    public PayBillingMailListeners(PayEmailSender sender, PayMailTemplates templates,
            PayMailProperties properties, PayBillingRecipientResolver recipients, String businessName) {
        this.sender = sender;
        this.templates = templates;
        this.properties = properties;
        this.recipients = recipients;
        this.businessName = businessName == null || businessName.isBlank() ? "Your account" : businessName;
    }

    @EventListener
    public void onCharge(PayChargeEvent event) {
        PayCharge charge = event.charge();
        if (charge.getStatus() == PayCharge.ChargeStatus.REQUIRES_ACTION) {
            Map<String, Object> model = baseChargeModel(charge);
            model.put("reason", charge.getFailureCode() != null ? charge.getFailureCode() : "authentication required");
            model.put("link", charge.getClientSecret() != null ? charge.getClientSecret() : charge.getProcessorId());
            send("payment-action-required", properties.getPaymentActionRequired(), charge.getCustomer(),
                    businessName + ": action needed to complete your payment", model);
            return;
        }
        switch (event.type()) {
            case CHARGE_SUCCEEDED -> send("receipt", properties.getReceipt(), charge.getCustomer(),
                    "Your receipt from " + businessName, baseChargeModel(charge));
            case CHARGE_REFUNDED -> {
                Map<String, Object> model = baseChargeModel(charge);
                model.put("refundedAmount", money(charge.getAmountRefunded()));
                send("refund", properties.getRefund(), charge.getCustomer(),
                        "Refund from " + businessName, model);
            }
            default -> { }
        }
    }

    @EventListener
    public void onInvoice(PayInvoiceEvent event) {
        PayInvoice invoice = event.invoice();
        if (event.type() == PayWebhookEvent.Type.INVOICE_PAYMENT_FAILED) {
            Map<String, Object> model = new HashMap<>();
            model.put("amount", money(invoice.getAmountDue()));
            model.put("currency", invoice.getAmountDue().currency().getCurrencyCode());
            model.put("reason", "payment failed");
            model.put("link", invoice.getHostedInvoiceUrl() != null
                    ? invoice.getHostedInvoiceUrl() : invoice.getProcessorId());
            send("payment-action-required", properties.getPaymentActionRequired(), invoice.getCustomer(),
                    businessName + ": your payment could not be completed", model);
        } else if (event.type() == PayWebhookEvent.Type.INVOICE_PAID && invoice.getSubscription() != null) {
            Map<String, Object> model = new HashMap<>();
            model.put("amount", money(invoice.getAmountPaid()));
            model.put("currency", invoice.getAmountPaid().currency().getCurrencyCode());
            model.put("periodEnd", String.valueOf(invoice.getPeriodEnd()));
            model.put("link", invoice.getHostedInvoiceUrl());
            send("subscription-renewal", properties.getRenewal(), invoice.getCustomer(),
                    "Your " + businessName + " subscription renewed", model);
        }
    }

    @EventListener
    public void onSubscription(PaySubscriptionEvent event) {
        if (event.type() != PayWebhookEvent.Type.SUBSCRIPTION_TRIAL_WILL_END) {
            return;
        }
        PaySubscription subscription = event.subscription();
        Map<String, Object> model = new HashMap<>();
        model.put("trialEndsAt", String.valueOf(subscription.getTrialEndsAt()));
        model.put("priceId", subscription.getPriceId());
        send("trial-will-end", properties.getTrialWillEnd(), subscription.getCustomer(),
                "Your " + businessName + " trial is ending soon", model);
    }

    private void send(String key, PayMailProperties.Type type, PayCustomer customer,
            String subject, Map<String, Object> model) {
        if (!properties.isTypeEnabled(type)) {
            return;
        }
        Optional<String> to = recipients.emailFor(customer);
        if (to.isEmpty()) {
            log.info("No billing recipient for customer {} — skipping '{}' email",
                    customer.getProcessorId(), key);
            return;
        }
        try {
            model.put("businessName", businessName);
            PayMailTemplates.Rendered rendered = templates.render(key, model);
            sender.send(new PayEmail(to.get(), subject, rendered.text(), rendered.html()));
        } catch (RuntimeException e) {
            log.error("Failed to send '{}' billing email to {} — continuing", key, to.get(), e);
        }
    }

    private Map<String, Object> baseChargeModel(PayCharge charge) {
        Map<String, Object> model = new HashMap<>();
        model.put("amount", money(charge.getAmount()));
        model.put("currency", charge.getAmount().currency().getCurrencyCode());
        model.put("date", String.valueOf(charge.getCreatedAt()));
        model.put("last4", charge.getCardLast4() != null ? charge.getCardLast4() : "");
        model.put("reference", charge.getProcessorId());
        return model;
    }

    private static String money(Money amount) {
        return amount.toMajorUnits().toPlainString();
    }
}
