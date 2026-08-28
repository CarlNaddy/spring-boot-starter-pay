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

import com.stripe.model.Charge;
import com.stripe.model.Customer;
import com.stripe.model.Invoice;
import com.stripe.model.PaymentIntent;
import com.stripe.model.PaymentMethod;
import com.stripe.model.Price;
import com.stripe.model.Subscription;
import com.stripe.model.SubscriptionItem;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.model.PayPaymentMethod;
import dev.payspring.core.model.PayPrice;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import java.time.Instant;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The single place a Stripe {@link Subscription}, {@link PaymentIntent} /
 * {@link Charge}, {@link Invoice}, {@link PaymentMethod} or {@link Price} is
 * turned into an upsert of the matching {@code pay-core} entity. Both the
 * mutating SPI methods on {@link StripeProcessor} and the webhook-driven sync
 * path use these methods, so the persisted field set is identical whichever way
 * a row is written.
 *
 * <p>When the owning {@link PayCustomer} cannot be resolved from the Stripe
 * {@code customer} id, the upsert logs and returns {@code null} rather than
 * throwing — a webhook for a customer this application does not track is not an
 * error.</p>
 */
public class StripeSyncMapper {

    private static final Logger log = LoggerFactory.getLogger(StripeSyncMapper.class);
    private static final String PROCESSOR = "stripe";
    private static final String DEFAULT_SUBSCRIPTION_NAME = "default";

    private final PayCustomerRepository customers;
    private final PayChargeRepository charges;
    private final PaySubscriptionRepository subscriptions;
    private final PayPaymentMethodRepository paymentMethods;
    private final PayInvoiceRepository invoices;
    private final PayPriceRepository prices;

    public StripeSyncMapper(PayCustomerRepository customers, PayChargeRepository charges,
            PaySubscriptionRepository subscriptions, PayPaymentMethodRepository paymentMethods,
            PayInvoiceRepository invoices, PayPriceRepository prices) {
        this.customers = customers;
        this.charges = charges;
        this.subscriptions = subscriptions;
        this.paymentMethods = paymentMethods;
        this.invoices = invoices;
        this.prices = prices;
    }

    // --- charges ---------------------------------------------------------------

    /** Upsert a {@link PayCharge} from a PaymentIntent. {@code known} may be null (webhook path). */
    public PayCharge upsertCharge(PaymentIntent intent, PayCustomer known, Instant eventTime) {
        PayCustomer customer = resolveCustomer(intent.getCustomer(), known);
        if (customer == null) {
            log.warn("No PayCustomer for Stripe customer {}; skipping charge {}", intent.getCustomer(), intent.getId());
            return null;
        }
        Money amount = Money.of(defaultLong(intent.getAmount()), currencyOf(intent.getCurrency()));
        PayCharge charge = charges.findByProcessorId(intent.getId())
                .orElseGet(() -> new PayCharge(customer, intent.getId(), amount,
                        mapChargeStatus(intent.getStatus())));
        charge.setStatus(mapChargeStatus(intent.getStatus()));
        if (charge.getStatus() == PayCharge.ChargeStatus.REQUIRES_ACTION) {
            charge.setClientSecret(intent.getClientSecret());
        }
        if (intent.getLastPaymentError() != null) {
            charge.setFailureCode(firstNonNull(intent.getLastPaymentError().getDeclineCode(),
                    intent.getLastPaymentError().getCode()));
            charge.setFailureMessage(intent.getLastPaymentError().getMessage());
        }
        applyCard(charge, intent);
        if (eventTime != null) {
            charge.setLastEventAt(eventTime);
        }
        return charges.save(charge);
    }

    /** Upsert a {@link PayCharge} from a Charge object (webhook {@code charge.*}). */
    public PayCharge upsertCharge(Charge charge, PayCustomer known, Instant eventTime) {
        String processorId = charge.getPaymentIntent() != null ? charge.getPaymentIntent() : charge.getId();
        PayCustomer customer = resolveCustomer(charge.getCustomer(), known);
        if (customer == null) {
            log.warn("No PayCustomer for Stripe customer {}; skipping charge {}", charge.getCustomer(), processorId);
            return null;
        }
        Money amount = Money.of(defaultLong(charge.getAmount()), currencyOf(charge.getCurrency()));
        PayCharge row = charges.findByProcessorId(processorId)
                .orElseGet(() -> new PayCharge(customer, processorId, amount, PayCharge.ChargeStatus.SUCCEEDED));
        long refundedTotal = defaultLong(charge.getAmountRefunded());
        long delta = refundedTotal - row.getAmountRefunded().minorUnits();
        if (delta != 0) {
            // applyRefund accumulates and recomputes status; feeding it the delta
            // keeps a replayed webhook idempotent.
            row.applyRefund(Money.of(delta, currencyOf(charge.getCurrency())));
        } else if (refundedTotal == 0) {
            row.setStatus("succeeded".equals(charge.getStatus())
                    ? PayCharge.ChargeStatus.SUCCEEDED
                    : PayCharge.ChargeStatus.FAILED);
        }
        if (eventTime != null) {
            row.setLastEventAt(eventTime);
        }
        return charges.save(row);
    }

    private void applyCard(PayCharge charge, PaymentIntent intent) {
        Charge latest = safeLatestCharge(intent);
        if (latest != null && latest.getPaymentMethodDetails() != null
                && latest.getPaymentMethodDetails().getCard() != null) {
            Charge.PaymentMethodDetails.Card card = latest.getPaymentMethodDetails().getCard();
            charge.setCardBrand(card.getBrand());
            charge.setCardLast4(card.getLast4());
            charge.setCardExpMonth(toInt(card.getExpMonth()));
            charge.setCardExpYear(toInt(card.getExpYear()));
            return;
        }
        PaymentMethod pm = safePaymentMethod(intent);
        if (pm != null && pm.getCard() != null) {
            charge.setCardBrand(pm.getCard().getBrand());
            charge.setCardLast4(pm.getCard().getLast4());
            charge.setCardExpMonth(toInt(pm.getCard().getExpMonth()));
            charge.setCardExpYear(toInt(pm.getCard().getExpYear()));
        }
    }

    private static Charge safeLatestCharge(PaymentIntent intent) {
        try {
            return intent.getLatestChargeObject();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static PaymentMethod safePaymentMethod(PaymentIntent intent) {
        try {
            return intent.getPaymentMethodObject();
        } catch (RuntimeException e) {
            return null;
        }
    }

    // --- subscriptions -------------------------------------------------------

    /**
     * Upsert a {@link PaySubscription} from a Stripe Subscription. {@code name}
     * is used only when creating the row; on update the existing slug is kept.
     */
    public PaySubscription upsertSubscription(Subscription sub, PayCustomer known, String name, Instant eventTime) {
        PayCustomer customer = resolveCustomer(sub.getCustomer(), known);
        if (customer == null) {
            log.warn("No PayCustomer for Stripe customer {}; skipping subscription {}",
                    sub.getCustomer(), sub.getId());
            return null;
        }
        SubscriptionItem item = firstItem(sub);
        String priceId = item != null && item.getPrice() != null ? item.getPrice().getId() : null;
        PaySubscription row = subscriptions.findByProcessorId(sub.getId())
                .orElseGet(() -> new PaySubscription(customer, sub.getId(),
                        priceId != null ? priceId : "", resolveName(name), mapSubscriptionStatus(sub.getStatus())));
        if (priceId != null) {
            row.setPriceId(priceId);
        }
        row.setStatus(mapSubscriptionStatus(sub.getStatus()));
        row.setCancelAtPeriodEnd(Boolean.TRUE.equals(sub.getCancelAtPeriodEnd()));
        if (item != null) {
            if (item.getQuantity() != null) {
                row.setQuantity(item.getQuantity());
            }
            row.setCurrentPeriodStart(toInstant(item.getCurrentPeriodStart()));
            row.setCurrentPeriodEnd(toInstant(item.getCurrentPeriodEnd()));
        }
        row.setTrialEndsAt(toInstant(sub.getTrialEnd()));
        if (sub.getEndedAt() != null) {
            row.setEndedAt(toInstant(sub.getEndedAt()));
        } else if (row.getStatus() == PaySubscription.SubscriptionStatus.CANCELED && row.getEndedAt() == null) {
            row.setEndedAt(Instant.now());
        }
        if (sub.getPauseCollection() != null) {
            row.setStatus(PaySubscription.SubscriptionStatus.PAUSED);
        }
        if (eventTime != null) {
            row.setLastEventAt(eventTime);
        }
        return subscriptions.save(row);
    }

    // --- payment methods ---------------------------------------------------

    public PayPaymentMethod upsertPaymentMethod(PaymentMethod pm, PayCustomer known, Instant eventTime) {
        PayCustomer customer = resolveCustomer(pm.getCustomer(), known);
        if (customer == null) {
            log.warn("No PayCustomer for Stripe customer {}; skipping payment method {}",
                    pm.getCustomer(), pm.getId());
            return null;
        }
        PayPaymentMethod row = paymentMethods.findByProcessorId(pm.getId())
                .orElseGet(() -> new PayPaymentMethod(customer, PROCESSOR, pm.getId(), mapPmType(pm.getType())));
        row.setType(mapPmType(pm.getType()));
        if (pm.getCard() != null) {
            row.setBrand(pm.getCard().getBrand());
            row.setLast4(pm.getCard().getLast4());
            row.setExpMonth(toInt(pm.getCard().getExpMonth()));
            row.setExpYear(toInt(pm.getCard().getExpYear()));
        }
        if (eventTime != null) {
            row.setLastEventAt(eventTime);
        }
        return paymentMethods.save(row);
    }

    // --- prices ------------------------------------------------------------

    public PayPrice upsertPrice(Price price, Instant eventTime) {
        PayPrice row = prices.findByProcessorAndProcessorId(PROCESSOR, price.getId())
                .orElseGet(() -> new PayPrice(PROCESSOR, price.getId(),
                        Money.of(defaultLong(price.getUnitAmount()), currencyOf(price.getCurrency())),
                        mapInterval(price.getRecurring() == null ? null : price.getRecurring().getInterval())));
        row.setUnitAmount(Money.of(defaultLong(price.getUnitAmount()), currencyOf(price.getCurrency())));
        row.setInterval(mapInterval(price.getRecurring() == null ? null : price.getRecurring().getInterval()));
        if (price.getRecurring() != null && price.getRecurring().getIntervalCount() != null) {
            row.setIntervalCount(price.getRecurring().getIntervalCount().intValue());
        }
        row.setProductId(price.getProduct());
        row.setNickname(price.getNickname());
        if (price.getActive() != null) {
            row.setActive(price.getActive());
        }
        row.setSyncedAt(eventTime != null ? eventTime : Instant.now());
        return prices.save(row);
    }

    // --- invoices --------------------------------------------------------

    public PayInvoice upsertInvoice(Invoice invoice, PayCustomer known, Instant eventTime) {
        PayCustomer customer = resolveCustomer(invoice.getCustomer(), known);
        if (customer == null) {
            log.warn("No PayCustomer for Stripe customer {}; skipping invoice {}",
                    invoice.getCustomer(), invoice.getId());
            return null;
        }
        String currency = currencyOf(invoice.getCurrency());
        Money due = Money.of(defaultLong(invoice.getAmountDue()), currency);
        Money paid = Money.of(defaultLong(invoice.getAmountPaid()), currency);
        PayInvoice row = invoices.findByProcessorId(invoice.getId())
                .orElseGet(() -> new PayInvoice(customer, invoice.getId(),
                        invoice.getStatus() != null ? invoice.getStatus() : "draft", due, paid));
        if (invoice.getStatus() != null) {
            row.setStatus(invoice.getStatus());
        }
        row.setAmountDue(due);
        row.setAmountPaid(paid);
        row.setHostedInvoiceUrl(invoice.getHostedInvoiceUrl());
        row.setPeriodStart(toInstant(invoice.getPeriodStart()));
        row.setPeriodEnd(toInstant(invoice.getPeriodEnd()));
        if (eventTime != null) {
            row.setLastEventAt(eventTime);
        }
        return invoices.save(row);
    }

    // --- customers ------------------------------------------------------

    /**
     * Reconcile a local {@link PayCustomer} with a Stripe {@code customer.updated}
     * event: refresh email/name/currency/default payment method. Returns
     * {@code null} when the customer is not tracked locally.
     */
    public PayCustomer upsertCustomer(Customer customer, Instant eventTime) {
        PayCustomer row = customers.findByProcessorAndProcessorId(PROCESSOR, customer.getId()).orElse(null);
        if (row == null) {
            log.warn("customer.updated for untracked Stripe customer {}", customer.getId());
            return null;
        }
        row.setEmail(customer.getEmail());
        row.setName(customer.getName());
        if (customer.getCurrency() != null) {
            row.setCurrency(customer.getCurrency().toUpperCase(Locale.ROOT));
        }
        if (customer.getInvoiceSettings() != null
                && customer.getInvoiceSettings().getDefaultPaymentMethod() != null) {
            row.setDefaultPaymentMethodId(customer.getInvoiceSettings().getDefaultPaymentMethod());
        }
        if (eventTime != null) {
            row.setLastEventAt(eventTime);
        }
        return customers.save(row);
    }

    /**
     * Handle {@code customer.deleted}: keep the row and its billing history, just
     * record that the processor customer is gone. Returns {@code null} when the
     * customer is not tracked locally.
     */
    public PayCustomer markCustomerDeleted(String stripeCustomerId, Instant eventTime) {
        PayCustomer row = customers.findByProcessorAndProcessorId(PROCESSOR, stripeCustomerId).orElse(null);
        if (row == null) {
            return null;
        }
        row.getMetadata().put("processor_deleted_at",
                (eventTime != null ? eventTime : Instant.now()).toString());
        if (eventTime != null) {
            row.setLastEventAt(eventTime);
        }
        return customers.save(row);
    }

    // --- shared helpers --------------------------------------------------

    private PayCustomer resolveCustomer(String stripeCustomerId, PayCustomer known) {
        if (known != null) {
            return known;
        }
        if (stripeCustomerId == null) {
            return null;
        }
        return customers.findByProcessorAndProcessorId(PROCESSOR, stripeCustomerId).orElse(null);
    }

    private static SubscriptionItem firstItem(Subscription sub) {
        if (sub.getItems() == null || sub.getItems().getData() == null || sub.getItems().getData().isEmpty()) {
            return null;
        }
        return sub.getItems().getData().get(0);
    }

    private static String resolveName(String name) {
        return name != null && !name.isBlank() ? name : DEFAULT_SUBSCRIPTION_NAME;
    }

    static PayCharge.ChargeStatus mapChargeStatus(String stripeStatus) {
        if (stripeStatus == null) {
            return PayCharge.ChargeStatus.FAILED;
        }
        return switch (stripeStatus) {
            case "succeeded", "processing", "requires_capture" -> PayCharge.ChargeStatus.SUCCEEDED;
            case "requires_action", "requires_confirmation", "requires_source_action" ->
                    PayCharge.ChargeStatus.REQUIRES_ACTION;
            default -> PayCharge.ChargeStatus.FAILED;
        };
    }

    static PaySubscription.SubscriptionStatus mapSubscriptionStatus(String stripeStatus) {
        if (stripeStatus == null) {
            return PaySubscription.SubscriptionStatus.INCOMPLETE;
        }
        return switch (stripeStatus) {
            case "trialing" -> PaySubscription.SubscriptionStatus.TRIALING;
            case "active" -> PaySubscription.SubscriptionStatus.ACTIVE;
            case "past_due" -> PaySubscription.SubscriptionStatus.PAST_DUE;
            case "canceled" -> PaySubscription.SubscriptionStatus.CANCELED;
            case "unpaid" -> PaySubscription.SubscriptionStatus.UNPAID;
            case "incomplete" -> PaySubscription.SubscriptionStatus.INCOMPLETE;
            case "incomplete_expired" -> PaySubscription.SubscriptionStatus.INCOMPLETE_EXPIRED;
            case "paused" -> PaySubscription.SubscriptionStatus.PAUSED;
            default -> PaySubscription.SubscriptionStatus.INCOMPLETE;
        };
    }

    private static PayPaymentMethod.PaymentMethodType mapPmType(String stripeType) {
        if (stripeType == null) {
            return PayPaymentMethod.PaymentMethodType.OTHER;
        }
        return switch (stripeType) {
            case "card" -> PayPaymentMethod.PaymentMethodType.CARD;
            case "us_bank_account", "sepa_debit", "bacs_debit", "au_becs_debit", "acss_debit" ->
                    PayPaymentMethod.PaymentMethodType.BANK_ACCOUNT;
            default -> PayPaymentMethod.PaymentMethodType.OTHER;
        };
    }

    static PayPrice.PriceInterval mapInterval(String stripeInterval) {
        if (stripeInterval == null) {
            return PayPrice.PriceInterval.ONE_TIME;
        }
        return switch (stripeInterval) {
            case "day" -> PayPrice.PriceInterval.DAY;
            case "week" -> PayPrice.PriceInterval.WEEK;
            case "month" -> PayPrice.PriceInterval.MONTH;
            case "year" -> PayPrice.PriceInterval.YEAR;
            default -> PayPrice.PriceInterval.ONE_TIME;
        };
    }

    private static String currencyOf(String stripeCurrency) {
        return stripeCurrency == null ? "USD" : stripeCurrency.toUpperCase(Locale.ROOT);
    }

    private static long defaultLong(Long value) {
        return value == null ? 0L : value;
    }

    private static Integer toInt(Long value) {
        return value == null ? null : value.intValue();
    }

    private static Instant toInstant(Long epochSeconds) {
        return epochSeconds == null ? null : Instant.ofEpochSecond(epochSeconds);
    }

    private static String firstNonNull(String a, String b) {
        return a != null ? a : b;
    }
}
