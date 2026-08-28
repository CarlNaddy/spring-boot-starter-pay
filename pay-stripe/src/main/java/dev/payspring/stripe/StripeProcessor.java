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

import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.Customer;
import com.stripe.model.Invoice;
import com.stripe.model.PaymentIntent;
import com.stripe.model.PaymentMethod;
import com.stripe.model.Price;
import com.stripe.model.SetupIntent;
import com.stripe.model.Subscription;
import com.stripe.model.SubscriptionItem;
import com.stripe.net.RequestOptions;
import com.stripe.param.CustomerCreateParams;
import com.stripe.param.CustomerUpdateParams;
import com.stripe.param.InvoiceListParams;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.PriceRetrieveParams;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.SetupIntentCreateParams;
import com.stripe.param.SubscriptionCreateParams;
import com.stripe.param.SubscriptionUpdateParams;
import com.stripe.param.checkout.SessionCreateParams;
import com.stripe.param.common.EmptyParam;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.exception.PayProcessorException;
import dev.payspring.core.model.BillingPortalSession;
import dev.payspring.core.model.ChargeParams;
import dev.payspring.core.model.CheckoutLineItem;
import dev.payspring.core.model.CheckoutMode;
import dev.payspring.core.model.CheckoutParams;
import dev.payspring.core.model.CheckoutSession;
import dev.payspring.core.model.CheckoutUrls;
import dev.payspring.core.model.CustomerParams;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Stripe-backed {@link PaymentProcessor}. Translates the processor-agnostic SPI
 * into {@code stripe-java} calls through an injected {@link StripeClient}, and
 * Stripe webhooks back into {@link PayWebhookEvent}. This is the only class in
 * the library that touches {@code com.stripe.*}; no public signature here exposes
 * a Stripe SDK type.
 *
 * <h2>Persistence</h2>
 * <p>Every mutating call persists its entity through {@link StripeSyncMapper}
 * (charges, subscriptions, payment methods, prices, invoices) or the customer
 * repository, and returns the managed instance — callers never {@code save()}.</p>
 *
 * <h2>Idempotency</h2>
 * <p>{@code createCustomer}, {@code charge}, {@code refund} and {@code subscribe}
 * forward the caller's {@link IdempotencyKey} to Stripe via {@link RequestOptions};
 * read calls send none.</p>
 *
 * <h2>SCA</h2>
 * <p>{@code charge} never attempts server-side 3-D Secure. When Stripe returns a
 * PaymentIntent that still needs authentication, the returned {@link PayCharge}
 * has status {@code REQUIRES_ACTION} and a populated {@code clientSecret}.</p>
 */
public class StripeProcessor implements PaymentProcessor {

    /** Registry key for this processor. */
    public static final String NAME = "stripe";

    private final StripeClient client;
    private final StripeWebhookVerifier webhookVerifier;
    private final StripeEventMapper eventMapper;
    private final StripeErrorTranslator errorTranslator;
    private final StripeIdMapper idMapper;
    private final StripeSyncMapper syncMapper;
    private final CheckoutUrls checkoutUrls;
    private final PayCustomerRepository customers;
    private final PaySubscriptionRepository subscriptions;
    private final PayChargeRepository charges;

    /**
     * Full-control constructor — every collaborator injected. Prefer
     * {@link #StripeProcessor(StripeClient, String, PayCustomerRepository,
     * PayChargeRepository, PaySubscriptionRepository, PayPaymentMethodRepository,
     * PayInvoiceRepository, PayPriceRepository)} in application wiring.
     */
    public StripeProcessor(StripeClient client, StripeWebhookVerifier webhookVerifier,
            StripeEventMapper eventMapper, StripeErrorTranslator errorTranslator, StripeIdMapper idMapper,
            StripeSyncMapper syncMapper, CheckoutUrls checkoutUrls, PayCustomerRepository customers,
            PaySubscriptionRepository subscriptions, PayChargeRepository charges) {
        this.client = client;
        this.webhookVerifier = webhookVerifier;
        this.eventMapper = eventMapper;
        this.errorTranslator = errorTranslator;
        this.idMapper = idMapper;
        this.syncMapper = syncMapper;
        this.checkoutUrls = checkoutUrls != null ? checkoutUrls : CheckoutUrls.EMPTY;
        this.customers = customers;
        this.subscriptions = subscriptions;
        this.charges = charges;
    }

    /** Convenience constructor: builds the helper collaborators from the client + secret. */
    public StripeProcessor(StripeClient client, String webhookSecret, PayCustomerRepository customers,
            PayChargeRepository charges, PaySubscriptionRepository subscriptions,
            PayPaymentMethodRepository paymentMethods, PayInvoiceRepository invoices,
            PayPriceRepository prices) {
        this(client,
                new StripeWebhookVerifier(webhookSecret),
                new StripeEventMapper(),
                new StripeErrorTranslator(),
                new StripeIdMapper(),
                new StripeSyncMapper(customers, charges, subscriptions, paymentMethods, invoices, prices),
                CheckoutUrls.EMPTY,
                customers, subscriptions, charges);
    }

    @Override
    public String name() {
        return NAME;
    }

    // --- customers ---------------------------------------------------------

    @Override
    public PayCustomer createCustomer(CustomerParams params, IdempotencyKey idempotencyKey) {
        try {
            CustomerCreateParams.Builder builder = CustomerCreateParams.builder()
                    .setMetadata(idMapper.encode(params.ownerType(), params.ownerId()));
            if (params.email() != null) {
                builder.setEmail(params.email());
            }
            if (params.name() != null) {
                builder.setName(params.name());
            }
            Customer stripeCustomer = client.v1().customers().create(builder.build(), options(idempotencyKey));
            PayCustomer customer = new PayCustomer(
                    params.ownerType(), params.ownerId(), NAME, stripeCustomer.getId());
            customer.setEmail(stripeCustomer.getEmail());
            customer.setName(stripeCustomer.getName());
            customer.getMetadata().putAll(idMapper.encode(params.ownerType(), params.ownerId()));
            return customers.save(customer);
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public PayCustomer findOrCreateCustomer(CustomerParams params) {
        return customers.findByOwnerTypeAndOwnerIdAndProcessor(params.ownerType(), params.ownerId(), NAME)
                .orElseGet(() -> createCustomer(params, null));
    }

    @Override
    public PayCustomer updateCustomer(PayCustomer customer, CustomerParams params) {
        try {
            CustomerUpdateParams.Builder builder = CustomerUpdateParams.builder()
                    .setMetadata(idMapper.encode(customer.getOwnerType(), customer.getOwnerId()));
            if (params.email() != null) {
                builder.setEmail(params.email());
            }
            if (params.name() != null) {
                builder.setName(params.name());
            }
            Customer updated = client.v1().customers().update(customer.getProcessorId(), builder.build());
            customer.setEmail(updated.getEmail());
            customer.setName(updated.getName());
            return customers.save(customer);
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    // --- charges ---------------------------------------------------------

    @Override
    public PayCharge charge(PayCustomer customer, ChargeParams params, IdempotencyKey idempotencyKey) {
        try {
            PaymentIntentCreateParams.Builder builder = PaymentIntentCreateParams.builder()
                    .setCustomer(customer.getProcessorId())
                    .setAmount(params.amount().minorUnits())
                    .setCurrency(params.amount().currency().getCurrencyCode().toLowerCase(Locale.ROOT))
                    .setConfirm(true)
                    .addExpand("latest_charge")
                    .addExpand("payment_method");
            if (params.description() != null) {
                builder.setDescription(params.description());
            }
            String paymentMethodId = params.paymentMethodId() != null
                    ? params.paymentMethodId()
                    : customer.getDefaultPaymentMethodId();
            if (paymentMethodId != null) {
                builder.setPaymentMethod(paymentMethodId);
            }
            if (params.offSession()) {
                builder.setOffSession(true);
            }
            PaymentIntent intent = client.v1().paymentIntents().create(builder.build(), options(idempotencyKey));
            return syncMapper.upsertCharge(intent, customer, null);
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public PayCharge refund(PayCharge charge, RefundParams params, IdempotencyKey idempotencyKey) {
        try {
            RefundCreateParams.Builder builder = RefundCreateParams.builder()
                    .setPaymentIntent(charge.getProcessorId());
            if (params.amount() != null) {
                builder.setAmount(params.amount().minorUnits());
            }
            RefundCreateParams.Reason reason = mapRefundReason(params.reason());
            if (reason != null) {
                builder.setReason(reason);
            }
            client.v1().refunds().create(builder.build(), options(idempotencyKey));
            charge.applyRefund(params.amount() != null
                    ? params.amount()
                    : charge.getAmount().minus(charge.getAmountRefunded()));
            return charges.save(charge);
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    // --- subscriptions --------------------------------------------------

    @Override
    public PaySubscription subscribe(PayCustomer customer, SubscriptionParams params,
            IdempotencyKey idempotencyKey) {
        try {
            long quantity = params.quantity() == null ? 1L : params.quantity();
            SubscriptionCreateParams.Builder builder = SubscriptionCreateParams.builder()
                    .setCustomer(customer.getProcessorId())
                    .setPaymentBehavior(SubscriptionCreateParams.PaymentBehavior.DEFAULT_INCOMPLETE)
                    .addItem(SubscriptionCreateParams.Item.builder()
                            .setPrice(params.priceId())
                            .setQuantity(quantity)
                            .build())
                    .addExpand("items");
            if (params.trialDays() != null) {
                builder.setTrialPeriodDays(params.trialDays().longValue());
            }
            if (params.paymentMethodId() != null) {
                builder.setDefaultPaymentMethod(params.paymentMethodId());
            }
            Subscription subscription = client.v1().subscriptions().create(builder.build(), options(idempotencyKey));
            return syncMapper.upsertSubscription(subscription, customer, params.name(), null);
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public PaySubscription cancelSubscription(PaySubscription subscription, boolean atPeriodEnd) {
        try {
            Subscription updated;
            if (atPeriodEnd) {
                updated = client.v1().subscriptions().update(subscription.getProcessorId(),
                        SubscriptionUpdateParams.builder()
                                .setCancelAtPeriodEnd(true)
                                .addExpand("items")
                                .build());
            } else {
                updated = client.v1().subscriptions().cancel(subscription.getProcessorId());
            }
            return syncMapper.upsertSubscription(updated, subscription.getCustomer(),
                    subscription.getName(), null);
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public PaySubscription swapPlan(PaySubscription subscription, String newPriceId) {
        try {
            Subscription current = client.v1().subscriptions().retrieve(subscription.getProcessorId());
            String itemId = firstItemId(current);
            SubscriptionUpdateParams.Item.Builder item = SubscriptionUpdateParams.Item.builder()
                    .setPrice(newPriceId);
            if (itemId != null) {
                item.setId(itemId);
            }
            Subscription updated = client.v1().subscriptions().update(subscription.getProcessorId(),
                    SubscriptionUpdateParams.builder()
                            .addItem(item.build())
                            .setProrationBehavior(SubscriptionUpdateParams.ProrationBehavior.CREATE_PRORATIONS)
                            .addExpand("items")
                            .build());
            return syncMapper.upsertSubscription(updated, subscription.getCustomer(),
                    subscription.getName(), null);
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public PaySubscription resume(PaySubscription subscription) {
        if (subscription.canceled() || subscription.getEndedAt() != null) {
            throw new PayProcessorException(NAME, "subscription_ended",
                    "Subscription " + subscription.getProcessorId() + " has already ended and cannot be resumed");
        }
        try {
            Subscription updated = client.v1().subscriptions().update(subscription.getProcessorId(),
                    SubscriptionUpdateParams.builder()
                            .setCancelAtPeriodEnd(false)
                            .addExpand("items")
                            .build());
            return syncMapper.upsertSubscription(updated, subscription.getCustomer(),
                    subscription.getName(), null);
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public PaySubscription pause(PaySubscription subscription) {
        try {
            Subscription updated = client.v1().subscriptions().update(subscription.getProcessorId(),
                    SubscriptionUpdateParams.builder()
                            .setPauseCollection(SubscriptionUpdateParams.PauseCollection.builder()
                                    .setBehavior(SubscriptionUpdateParams.PauseCollection.Behavior.MARK_UNCOLLECTIBLE)
                                    .build())
                            .addExpand("items")
                            .build());
            PaySubscription row = syncMapper.upsertSubscription(updated, subscription.getCustomer(),
                    subscription.getName(), null);
            if (row != null && row.getStatus() != PaySubscription.SubscriptionStatus.PAUSED) {
                row.setStatus(PaySubscription.SubscriptionStatus.PAUSED);
                row = subscriptions.save(row);
            }
            return row;
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public PaySubscription unpause(PaySubscription subscription) {
        try {
            Subscription updated = client.v1().subscriptions().update(subscription.getProcessorId(),
                    SubscriptionUpdateParams.builder()
                            .setPauseCollection(EmptyParam.EMPTY)
                            .addExpand("items")
                            .build());
            PaySubscription row = syncMapper.upsertSubscription(updated, subscription.getCustomer(),
                    subscription.getName(), null);
            if (row != null && row.getStatus() == PaySubscription.SubscriptionStatus.PAUSED) {
                row.setStatus(PaySubscription.SubscriptionStatus.ACTIVE);
                row = subscriptions.save(row);
            }
            return row;
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public PaySubscription changeQuantity(PaySubscription subscription, long quantity) {
        try {
            Subscription current = client.v1().subscriptions().retrieve(subscription.getProcessorId());
            String itemId = firstItemId(current);
            SubscriptionUpdateParams.Item.Builder item = SubscriptionUpdateParams.Item.builder()
                    .setQuantity(quantity);
            if (itemId != null) {
                item.setId(itemId);
            }
            Subscription updated = client.v1().subscriptions().update(subscription.getProcessorId(),
                    SubscriptionUpdateParams.builder()
                            .addItem(item.build())
                            .setProrationBehavior(SubscriptionUpdateParams.ProrationBehavior.CREATE_PRORATIONS)
                            .addExpand("items")
                            .build());
            return syncMapper.upsertSubscription(updated, subscription.getCustomer(),
                    subscription.getName(), null);
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    // --- payment methods / prices / invoices --------------------------

    @Override
    public SetupIntentResult createSetupIntent(PayCustomer customer) {
        try {
            SetupIntent setupIntent = client.v1().setupIntents().create(SetupIntentCreateParams.builder()
                    .setCustomer(customer.getProcessorId())
                    .setUsage(SetupIntentCreateParams.Usage.OFF_SESSION)
                    .build());
            return new SetupIntentResult(setupIntent.getClientSecret(), setupIntent.getId());
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public CheckoutSession createCheckoutSession(PayCustomer customer, CheckoutParams params) {
        String successUrl = checkoutUrls.requireSuccessUrl(params.successUrl());
        String cancelUrl = checkoutUrls.requireCancelUrl(params.cancelUrl());
        try {
            SessionCreateParams.Builder builder = SessionCreateParams.builder()
                    .setCustomer(customer.getProcessorId())
                    .setMode(mapCheckoutMode(params.mode()))
                    .setSuccessUrl(successUrl)
                    .setCancelUrl(cancelUrl)
                    .setAllowPromotionCodes(params.allowPromotionCodes());
            for (CheckoutLineItem item : params.lineItems()) {
                builder.addLineItem(SessionCreateParams.LineItem.builder()
                        .setPrice(item.priceId())
                        .setQuantity(item.quantity())
                        .build());
            }
            if (params.clientReferenceId() != null) {
                builder.setClientReferenceId(params.clientReferenceId());
            }
            if (params.trialPeriodDays() != null && params.mode() == CheckoutMode.SUBSCRIPTION) {
                builder.setSubscriptionData(SessionCreateParams.SubscriptionData.builder()
                        .setTrialPeriodDays(params.trialPeriodDays().longValue())
                        .build());
            }
            idMapper.encode(customer.getOwnerType(), customer.getOwnerId()).forEach(builder::putMetadata);
            params.metadata().forEach(builder::putMetadata);

            com.stripe.model.checkout.Session session = client.v1().checkout().sessions()
                    .create(builder.build(), options(idempotencyKeyFor(customer, params)));
            return new CheckoutSession(session.getId(), session.getUrl(),
                    params.mode(), session.getPaymentStatus());
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public BillingPortalSession createBillingPortalSession(PayCustomer customer, String returnUrl) {
        String resolvedReturnUrl = checkoutUrls.requirePortalReturnUrl(returnUrl);
        try {
            com.stripe.model.billingportal.Session session = client.v1().billingPortal().sessions()
                    .create(com.stripe.param.billingportal.SessionCreateParams.builder()
                            .setCustomer(customer.getProcessorId())
                            .setReturnUrl(resolvedReturnUrl)
                            .build());
            return new BillingPortalSession(session.getId(), session.getUrl());
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public PayPaymentMethod retrievePaymentMethod(String processorId) {
        try {
            PaymentMethod paymentMethod = client.v1().paymentMethods().retrieve(processorId);
            PayPaymentMethod row = syncMapper.upsertPaymentMethod(paymentMethod, null, null);
            if (row == null) {
                throw new PayProcessorException(NAME, "payment_method_unattached",
                        "Payment method " + processorId + " is not attached to a known customer");
            }
            return row;
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public PayPrice syncPrice(String priceId) {
        try {
            Price price = client.v1().prices().retrieve(priceId,
                    PriceRetrieveParams.builder().addExpand("product").build());
            return syncMapper.upsertPrice(price, null);
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    @Override
    public List<PayInvoice> listInvoices(PayCustomer customer) {
        try {
            List<PayInvoice> result = new ArrayList<>();
            for (Invoice invoice : client.v1().invoices()
                    .list(InvoiceListParams.builder()
                            .setCustomer(customer.getProcessorId())
                            .setLimit(100L)
                            .build())
                    .getData()) {
                PayInvoice row = syncMapper.upsertInvoice(invoice, customer, null);
                if (row != null) {
                    result.add(row);
                }
            }
            return result;
        } catch (StripeException e) {
            throw errorTranslator.translate(e);
        }
    }

    // --- webhooks ------------------------------------------------------

    @Override
    public PayWebhookEvent parseWebhook(String rawBody, String signatureHeader) {
        return eventMapper.toPayWebhookEvent(webhookVerifier.verify(rawBody, signatureHeader));
    }

    /**
     * The admin "retry" path: the payload was signature-verified when first
     * received and stored, so re-deserialize it straight to a Stripe
     * {@link com.stripe.model.Event} (no {@code Stripe-Signature} header is kept)
     * and re-map it.
     */
    @Override
    public PayWebhookEvent reparseStoredWebhook(String rawBody) {
        return eventMapper.toPayWebhookEvent(
                com.stripe.net.ApiResource.GSON.fromJson(rawBody, com.stripe.model.Event.class));
    }

    // --- helpers ------------------------------------------------------

    private static RequestOptions options(IdempotencyKey key) {
        RequestOptions.RequestOptionsBuilder builder = RequestOptions.builder();
        if (key != null) {
            builder.setIdempotencyKey(key.value());
        }
        return builder.build();
    }

    private static String firstItemId(Subscription subscription) {
        if (subscription.getItems() == null || subscription.getItems().getData() == null
                || subscription.getItems().getData().isEmpty()) {
            return null;
        }
        SubscriptionItem item = subscription.getItems().getData().get(0);
        return item == null ? null : item.getId();
    }

    private static SessionCreateParams.Mode mapCheckoutMode(CheckoutMode mode) {
        return switch (mode) {
            case PAYMENT -> SessionCreateParams.Mode.PAYMENT;
            case SUBSCRIPTION -> SessionCreateParams.Mode.SUBSCRIPTION;
            case SETUP -> SessionCreateParams.Mode.SETUP;
        };
    }

    private static IdempotencyKey idempotencyKeyFor(PayCustomer customer, CheckoutParams params) {
        String reference = params.clientReferenceId() != null ? params.clientReferenceId() : "none";
        return IdempotencyKey.of("checkout", customer.getProcessorId(), reference);
    }

    private static RefundCreateParams.Reason mapRefundReason(String reason) {
        if (reason == null) {
            return null;
        }
        return switch (reason.toLowerCase(Locale.ROOT)) {
            case "duplicate" -> RefundCreateParams.Reason.DUPLICATE;
            case "fraudulent" -> RefundCreateParams.Reason.FRAUDULENT;
            case "requested_by_customer", "requested by customer" -> RefundCreateParams.Reason.REQUESTED_BY_CUSTOMER;
            default -> null;
        };
    }
}
