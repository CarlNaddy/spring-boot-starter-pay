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

import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.exception.PayCardDeclinedException;
import dev.payspring.core.exception.PayProcessorException;
import dev.payspring.core.model.BillingPortalSession;
import dev.payspring.core.model.ChargeParams;
import dev.payspring.core.model.CheckoutParams;
import dev.payspring.core.model.CheckoutSession;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.model.PayPaymentMethod;
import dev.payspring.core.model.PayPrice;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.RefundParams;
import dev.payspring.core.model.SubscriptionParams;
import dev.payspring.core.processor.IdempotencyKey;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.SetupIntentResult;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An in-memory {@link PaymentProcessor} ({@code name() == "fake"}) that implements
 * the whole SPI against the {@code pay-core} repositories with no network — the
 * counterpart to the Rails Pay gem's {@code Pay::FakeProcessor}. A downstream app
 * turns it on with a single property and can then exercise subscribe / charge /
 * trial / cancel / webhook flows in tests with no Stripe account.
 *
 * <p><strong>For local development and tests only.</strong> It never contacts a
 * real provider and its {@link #parseWebhook} accepts unsigned envelopes, so it
 * must not be the active processor in production.</p>
 *
 * <h2>Simulated failures</h2>
 * <p>A {@code charge} whose amount (in minor units) equals {@link #DECLINE_AMOUNT}
 * raises {@link PayCardDeclinedException} and persists nothing; one equal to
 * {@link #ACTION_REQUIRED_AMOUNT} returns a {@code REQUIRES_ACTION} charge with a
 * fake {@code clientSecret}. Every other amount succeeds.</p>
 *
 * <h2>Determinism</h2>
 * <p>Processor ids come from a per-instance {@link FakeIds} counter
 * ({@code fake_cus_1}, {@code fake_pi_1}, …) — no wall-clock, no randomness.</p>
 */
public class FakePaymentProcessor implements PaymentProcessor {

    /** Registry key for this processor. */
    public static final String NAME = "fake";

    /** A {@code charge} for exactly this many minor units simulates a hard decline. */
    public static final long DECLINE_AMOUNT = 42_00L;

    /** A {@code charge} for exactly this many minor units simulates an SCA / 3-D Secure step. */
    public static final long ACTION_REQUIRED_AMOUNT = 43_00L;

    private static final long PERIOD_DAYS = 30L;
    private static final Pattern DATA_ID = Pattern.compile("\"data\"\\s*:\\s*\\{[^}]*?\"id\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern ENVELOPE_ID = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern TYPE = Pattern.compile("\"type\"\\s*:\\s*\"([^\"]*)\"");

    private final PayCustomerRepository customers;
    private final PayChargeRepository charges;
    private final PaySubscriptionRepository subscriptions;
    private final PayPaymentMethodRepository paymentMethods;
    private final PayInvoiceRepository invoices;
    private final PayPriceRepository prices;
    private final FakeIds ids;

    /** Prices seeded by {@link #registerPrice}; {@code syncPrice} falls back to a default when absent. */
    private final Map<String, PayPrice> priceTable = new HashMap<>();

    public FakePaymentProcessor(PayCustomerRepository customers, PayChargeRepository charges,
            PaySubscriptionRepository subscriptions, PayPaymentMethodRepository paymentMethods,
            PayInvoiceRepository invoices, PayPriceRepository prices) {
        this(customers, charges, subscriptions, paymentMethods, invoices, prices, new FakeIds());
    }

    public FakePaymentProcessor(PayCustomerRepository customers, PayChargeRepository charges,
            PaySubscriptionRepository subscriptions, PayPaymentMethodRepository paymentMethods,
            PayInvoiceRepository invoices, PayPriceRepository prices, FakeIds ids) {
        this.customers = customers;
        this.charges = charges;
        this.subscriptions = subscriptions;
        this.paymentMethods = paymentMethods;
        this.invoices = invoices;
        this.prices = prices;
        this.ids = ids;
    }

    /**
     * Seed the amount/interval a later {@link #syncPrice} call should report for
     * {@code priceId}. Without this, {@code syncPrice} returns a default
     * {@code 1000}-minor-unit monthly price.
     */
    public void registerPrice(String priceId, Money unitAmount, PayPrice.PriceInterval interval) {
        PayPrice price = new PayPrice(NAME, priceId, unitAmount, interval);
        price.setProductId("fake_prod");
        priceTable.put(priceId, price);
    }

    @Override
    public String name() {
        return NAME;
    }

    // --- customers ------------------------------------------------------------

    @Override
    public PayCustomer createCustomer(CustomerParams params, IdempotencyKey idempotencyKey) {
        PayCustomer customer = new PayCustomer(
                params.ownerType(), params.ownerId(), NAME, ids.next("fake_cus"));
        customer.setEmail(params.email());
        customer.setName(params.name());
        return customers.save(customer);
    }

    @Override
    public PayCustomer findOrCreateCustomer(CustomerParams params) {
        return customers.findByOwnerTypeAndOwnerIdAndProcessor(params.ownerType(), params.ownerId(), NAME)
                .orElseGet(() -> createCustomer(params, null));
    }

    @Override
    public PayCustomer updateCustomer(PayCustomer customer, CustomerParams params) {
        if (params.email() != null) {
            customer.setEmail(params.email());
        }
        if (params.name() != null) {
            customer.setName(params.name());
        }
        return customers.save(customer);
    }

    // --- charges -------------------------------------------------------------

    @Override
    public PayCharge charge(PayCustomer customer, ChargeParams params, IdempotencyKey idempotencyKey) {
        long minorUnits = params.amount().minorUnits();
        if (minorUnits == DECLINE_AMOUNT) {
            throw new PayCardDeclinedException(NAME, "card_declined",
                    "FakePaymentProcessor: simulated decline for amount " + params.amount());
        }
        if (minorUnits == ACTION_REQUIRED_AMOUNT) {
            PayCharge pending = new PayCharge(customer, ids.next("fake_pi"), params.amount(),
                    PayCharge.ChargeStatus.REQUIRES_ACTION);
            pending.setClientSecret(ids.next("fake_secret"));
            return charges.save(pending);
        }
        PayCharge charge = new PayCharge(customer, ids.next("fake_pi"), params.amount(),
                PayCharge.ChargeStatus.SUCCEEDED);
        charge.setCardBrand("visa");
        charge.setCardLast4("4242");
        return charges.save(charge);
    }

    @Override
    public PayCharge refund(PayCharge charge, RefundParams params, IdempotencyKey idempotencyKey) {
        Money amount = params.amount() != null
                ? params.amount()
                : charge.getAmount().minus(charge.getAmountRefunded());
        charge.applyRefund(amount);
        return charges.save(charge);
    }

    // --- subscriptions ----------------------------------------------------

    @Override
    public PaySubscription subscribe(PayCustomer customer, SubscriptionParams params,
            IdempotencyKey idempotencyKey) {
        boolean trial = params.trialDays() != null;
        PaySubscription subscription = new PaySubscription(customer, ids.next("fake_sub"),
                params.priceId(), params.name(),
                trial ? PaySubscription.SubscriptionStatus.TRIALING
                        : PaySubscription.SubscriptionStatus.ACTIVE);
        Instant now = Instant.now();
        subscription.setCurrentPeriodStart(now);
        subscription.setCurrentPeriodEnd(now.plus(PERIOD_DAYS, ChronoUnit.DAYS));
        subscription.setQuantity(params.quantity() == null ? 1L : params.quantity());
        if (trial) {
            subscription.setTrialEndsAt(now.plus(params.trialDays(), ChronoUnit.DAYS));
        }
        return subscriptions.save(subscription);
    }

    @Override
    public PaySubscription cancelSubscription(PaySubscription subscription, boolean atPeriodEnd) {
        if (atPeriodEnd) {
            subscription.setCancelAtPeriodEnd(true);
        } else {
            subscription.setStatus(PaySubscription.SubscriptionStatus.CANCELED);
            subscription.setEndedAt(Instant.now());
        }
        return subscriptions.save(subscription);
    }

    @Override
    public PaySubscription swapPlan(PaySubscription subscription, String newPriceId) {
        subscription.setPriceId(newPriceId);
        return subscriptions.save(subscription);
    }

    @Override
    public PaySubscription resume(PaySubscription subscription) {
        if (subscription.canceled() || subscription.getEndedAt() != null) {
            throw new PayProcessorException(NAME, "subscription_ended",
                    "FakePaymentProcessor: subscription " + subscription.getProcessorId()
                            + " has already ended and cannot be resumed");
        }
        subscription.setCancelAtPeriodEnd(false);
        return subscriptions.save(subscription);
    }

    @Override
    public PaySubscription pause(PaySubscription subscription) {
        subscription.setStatus(PaySubscription.SubscriptionStatus.PAUSED);
        return subscriptions.save(subscription);
    }

    @Override
    public PaySubscription unpause(PaySubscription subscription) {
        subscription.setStatus(PaySubscription.SubscriptionStatus.ACTIVE);
        return subscriptions.save(subscription);
    }

    @Override
    public PaySubscription changeQuantity(PaySubscription subscription, long quantity) {
        subscription.setQuantity(quantity);
        return subscriptions.save(subscription);
    }

    // --- payment methods / prices / invoices -----------------------------

    @Override
    public SetupIntentResult createSetupIntent(PayCustomer customer) {
        long n = ids.nextNumber();
        return new SetupIntentResult("fake_seti_secret_" + n, "fake_seti_" + n);
    }

    @Override
    public CheckoutSession createCheckoutSession(PayCustomer customer, CheckoutParams params) {
        String id = ids.next("fake_cs");
        return new CheckoutSession(id, "/pay/fake/checkout/" + id, params.mode(), "unpaid");
    }

    @Override
    public BillingPortalSession createBillingPortalSession(PayCustomer customer, String returnUrl) {
        String id = ids.next("fake_bps");
        return new BillingPortalSession(id, "/pay/fake/portal/" + id);
    }

    @Override
    public PayPaymentMethod retrievePaymentMethod(String processorId) {
        return paymentMethods.findByProcessorId(processorId)
                .orElseGet(() -> {
                    PayCustomer owner = soleCustomer();
                    PayPaymentMethod pm = new PayPaymentMethod(owner, NAME, processorId,
                            PayPaymentMethod.PaymentMethodType.CARD);
                    pm.setBrand("visa");
                    pm.setLast4("4242");
                    return paymentMethods.save(pm);
                });
    }

    @Override
    public PayPrice syncPrice(String priceId) {
        PayPrice template = priceTable.get(priceId);
        Money unitAmount = template != null ? template.getUnitAmount() : Money.of(1000L, "USD");
        PayPrice.PriceInterval interval = template != null
                ? template.getInterval()
                : PayPrice.PriceInterval.MONTH;
        PayPrice price = prices.findByProcessorAndProcessorId(NAME, priceId)
                .orElseGet(() -> new PayPrice(NAME, priceId, unitAmount, interval));
        price.setUnitAmount(unitAmount);
        price.setInterval(interval);
        price.setProductId("fake_prod");
        price.setActive(true);
        return prices.save(price);
    }

    @Override
    public List<PayInvoice> listInvoices(PayCustomer customer) {
        List<PayInvoice> existing = invoices.findByCustomer_IdOrderByCreatedAtDesc(customer.getId());
        if (!existing.isEmpty()) {
            return existing;
        }
        PayInvoice invoice = new PayInvoice(customer, ids.next("fake_in"), "paid",
                Money.of(1000L, "USD"), Money.of(1000L, "USD"));
        return List.of(invoices.save(invoice));
    }

    // --- webhooks -----------------------------------------------------

    /**
     * Parse a {@link FakeWebhooks} envelope ({@code {"type": ..., "id": ...,
     * "data": {"id": ...}}}). The {@code signatureHeader} is ignored — this
     * processor is test-only. Unknown types map to {@link PayWebhookEvent.Type#UNKNOWN}.
     */
    @Override
    public PayWebhookEvent parseWebhook(String rawBody, String signatureHeader) {
        String eventId = firstGroup(ENVELOPE_ID, rawBody);
        String objectId = firstGroup(DATA_ID, rawBody);
        PayWebhookEvent.Type type = parseType(firstGroup(TYPE, rawBody));

        Map<String, Object> data = new HashMap<>();
        String key = idKeyFor(type);
        if (key != null && objectId != null) {
            data.put(key, objectId);
        }
        return new PayWebhookEvent(NAME, eventId, type, Instant.now(), data);
    }

    // --- helpers ----------------------------------------------------

    private PayCustomer soleCustomer() {
        List<PayCustomer> all = customers.findAll();
        if (all.size() != 1) {
            throw new PayProcessorException(NAME, "payment_method_unresolved",
                    "FakePaymentProcessor.retrievePaymentMethod cannot resolve a customer: "
                            + all.size() + " customers exist. Create the PayPaymentMethod row first, "
                            + "or keep exactly one customer.");
        }
        return all.get(0);
    }

    private static PayWebhookEvent.Type parseType(String raw) {
        if (raw == null) {
            return PayWebhookEvent.Type.UNKNOWN;
        }
        try {
            return PayWebhookEvent.Type.valueOf(raw);
        } catch (IllegalArgumentException e) {
            return PayWebhookEvent.Type.UNKNOWN;
        }
    }

    private static String idKeyFor(PayWebhookEvent.Type type) {
        String n = type.name();
        if (n.startsWith("CHARGE")) {
            return PayWebhookEvent.CHARGE_ID;
        }
        if (n.startsWith("SUBSCRIPTION")) {
            return PayWebhookEvent.SUBSCRIPTION_ID;
        }
        if (n.startsWith("INVOICE")) {
            return PayWebhookEvent.INVOICE_ID;
        }
        if (n.startsWith("PAYMENT_METHOD")) {
            return PayWebhookEvent.PAYMENT_METHOD_ID;
        }
        if (n.startsWith("CUSTOMER")) {
            return PayWebhookEvent.CUSTOMER_ID;
        }
        return null;
    }

    private static String firstGroup(Pattern pattern, String input) {
        if (input == null) {
            return null;
        }
        Matcher matcher = pattern.matcher(input);
        return matcher.find() ? matcher.group(1) : null;
    }
}
