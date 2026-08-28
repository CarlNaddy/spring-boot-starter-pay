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
package dev.payspring.core.processor;

import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.model.BillingPortalSession;
import dev.payspring.core.model.ChargeParams;
import dev.payspring.core.model.CheckoutParams;
import dev.payspring.core.model.CheckoutSession;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.model.PayPaymentMethod;
import dev.payspring.core.model.PayPrice;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.RefundParams;
import dev.payspring.core.model.SubscriptionParams;
import java.util.List;

/**
 * The single interface every payment-provider adapter (Stripe, and later Paddle,
 * Braintree, …) implements. Consuming application code depends only on this
 * interface and the {@code dev.payspring.core.*} types it references — never on a
 * provider SDK class — mirroring how the Rails Pay gem lets you swap
 * {@code pay_stripe} for {@code pay_paddle} with no call-site changes.
 *
 * <h2>Persistence contract</h2>
 * <p>Every mutating method ({@code createCustomer}, {@code charge},
 * {@code refund}, {@code subscribe}, {@code cancelSubscription},
 * {@code swapPlan}, {@code resume}, {@code pause}, {@code unpause},
 * {@code changeQuantity}, {@code createSetupIntent}, {@code syncPrice}) upserts
 * its entity through the {@code pay-core} repositories and returns the managed
 * instance. Callers never need to {@code save()} the result.</p>
 *
 * <h2>Idempotency</h2>
 * <p>{@code createCustomer}, {@code charge}, {@code refund} and {@code subscribe}
 * accept a caller-supplied {@link IdempotencyKey}. The adapter forwards it to the
 * provider so a retried application call cannot double-charge. The key must be
 * deterministic for the logical operation; pass {@code null} to opt out.</p>
 *
 * <h2>Processor selection</h2>
 * <p>Application code does not pick a processor directly; it asks the
 * {@link PaymentProcessorRegistry}. Operations on an existing
 * {@link PayCustomer} use the processor named by {@link PayCustomer#getProcessor()}
 * ({@code registry.forCustomer(customer)}); creating a new customer uses
 * {@link PaymentProcessorRegistry#getDefault()}. A customer never changes
 * processor implicitly.</p>
 */
public interface PaymentProcessor {

    /** Unique key identifying this processor, e.g. {@code "stripe"} or {@code "fake"}. */
    String name();

    // --- customers ---

    PayCustomer createCustomer(CustomerParams params, IdempotencyKey idempotencyKey);

    default PayCustomer createCustomer(CustomerParams params) {
        return createCustomer(params, null);
    }

    /** Look up an existing {@code PayCustomer} for the owner + this processor, else create one. */
    PayCustomer findOrCreateCustomer(CustomerParams params);

    /** Push local email/name/metadata changes to the provider and persist. */
    PayCustomer updateCustomer(PayCustomer customer, CustomerParams params);

    // --- charges ---

    PayCharge charge(PayCustomer customer, ChargeParams params, IdempotencyKey idempotencyKey);

    default PayCharge charge(PayCustomer customer, ChargeParams params) {
        return charge(customer, params, null);
    }

    PayCharge refund(PayCharge charge, RefundParams params, IdempotencyKey idempotencyKey);

    default PayCharge refund(PayCharge charge, RefundParams params) {
        return refund(charge, params, null);
    }

    // --- subscriptions ---

    PaySubscription subscribe(PayCustomer customer, SubscriptionParams params, IdempotencyKey idempotencyKey);

    default PaySubscription subscribe(PayCustomer customer, SubscriptionParams params) {
        return subscribe(customer, params, null);
    }

    /**
     * Cancel a subscription. When {@code atPeriodEnd} is {@code true} the
     * subscription stays {@code ACTIVE} with {@code cancelAtPeriodEnd = true};
     * otherwise it ends immediately ({@code CANCELED}, {@code endedAt} set).
     */
    PaySubscription cancelSubscription(PaySubscription subscription, boolean atPeriodEnd);

    /** Replace the subscription's price, prorating the change. */
    PaySubscription swapPlan(PaySubscription subscription, String newPriceId);

    /** Undo a pending {@code cancelAtPeriodEnd} while still within the grace period. */
    PaySubscription resume(PaySubscription subscription);

    /** Pause billing on the subscription ({@code PAUSED}). */
    PaySubscription pause(PaySubscription subscription);

    /** Resume billing on a paused subscription. */
    PaySubscription unpause(PaySubscription subscription);

    /** Change the seat/unit quantity, prorating the change. */
    PaySubscription changeQuantity(PaySubscription subscription, long quantity);

    // --- payment methods / prices / invoices ---

    /** Start a flow for saving a card without charging it. */
    SetupIntentResult createSetupIntent(PayCustomer customer);

    // --- hosted flows ---

    /**
     * Create a provider-hosted Checkout session. The returned
     * {@link CheckoutSession#url()} is the page to redirect the customer to; no
     * card data passes through the application. Success/cancel URLs come from
     * {@code params} when set, else from {@code pay.checkout.default-*-url}, else
     * the call fails fast.
     */
    CheckoutSession createCheckoutSession(PayCustomer customer, CheckoutParams params);

    /**
     * Create a provider-hosted Billing Portal session where the customer manages
     * plans, payment methods, and invoices. {@code returnUrl} may be {@code null}
     * to fall back to {@code pay.checkout.default-portal-return-url}.
     */
    BillingPortalSession createBillingPortalSession(PayCustomer customer, String returnUrl);

    /** Fetch a payment method from the provider and persist a {@link PayPaymentMethod}. */
    PayPaymentMethod retrievePaymentMethod(String processorId);

    /** Fetch a price from the provider and upsert the local {@link PayPrice} cache. */
    PayPrice syncPrice(String priceId);

    /** List the customer's invoices from the provider (also upserted locally). */
    List<PayInvoice> listInvoices(PayCustomer customer);

    // --- webhooks ---

    /**
     * Verify and normalize an inbound webhook into a processor-agnostic
     * {@link PayWebhookEvent}. Implementations verify the signature against their
     * signing secret before returning, and throw
     * {@link dev.payspring.core.exception.PayInvalidWebhookSignatureException} on
     * failure. The {@code rawBody} must be the exact received bytes — never a
     * re-serialized copy.
     */
    PayWebhookEvent parseWebhook(String rawBody, String signatureHeader);

    /**
     * Re-normalize a webhook body that was already verified and persisted (in
     * {@code pay_webhook_event_log.payload}) — used by the admin "retry" action to
     * re-run state sync and dispatch without a signature header, which is not
     * stored. Adapters that verify signatures override this to skip verification
     * of trusted, at-rest data. The default simply delegates to
     * {@link #parseWebhook(String, String)} with a {@code null} signature, which
     * suits adapters that do not sign (e.g. the fake processor).
     */
    default PayWebhookEvent reparseStoredWebhook(String rawBody) {
        return parseWebhook(rawBody, null);
    }
}
