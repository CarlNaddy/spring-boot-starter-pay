package dev.payspring.core.processor;

import dev.payspring.core.model.*;

/**
 * The single interface every payment provider adapter (Stripe, Paddle, Braintree...)
 * must implement. Consuming application code should depend on this interface only,
 * never on a processor-specific class, mirroring how the Rails "Pay" gem lets you
 * swap {@code pay_stripe} for {@code pay_paddle} with no call-site changes.
 */
public interface PaymentProcessor {

    /**
     * Unique key identifying this processor, e.g. "stripe", "paddle".
     * Used to route webhooks and to tag PayCustomer#processor.
     */
    String name();

    PayCustomer createCustomer(CustomerParams params);

    PayCustomer findOrCreateCustomer(CustomerParams params);

    PayCharge charge(PayCustomer customer, ChargeParams params);

    PayCharge refund(PayCharge charge, RefundParams params);

    PaySubscription subscribe(PayCustomer customer, SubscriptionParams params);

    PaySubscription cancelSubscription(PaySubscription subscription, boolean atPeriodEnd);

    PaySubscription swapPlan(PaySubscription subscription, String newPriceId);

    /**
     * Verifies and normalizes an inbound webhook payload into a processor-agnostic
     * {@link dev.payspring.core.event.PayWebhookEvent}. Implementations are responsible
     * for signature verification using their own SDK before returning.
     */
    dev.payspring.core.event.PayWebhookEvent parseWebhook(String rawBody, String signatureHeader);
}
