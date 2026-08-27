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

import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.*;
import com.stripe.net.Webhook;
import com.stripe.param.*;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.exception.InvalidWebhookException;
import dev.payspring.core.model.*;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.repository.PayCustomerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Stripe-backed {@link PaymentProcessor}. Translates our processor-agnostic
 * domain calls into Stripe SDK calls, and Stripe webhook payloads back into
 * {@link PayWebhookEvent}. This is the class people mean when they say
 * "just give me Stripe" — everything else in the starter is plumbing around it.
 */
public class StripeProcessor implements PaymentProcessor {

    private static final Logger log = LoggerFactory.getLogger(StripeProcessor.class);

    private final String webhookSecret;
    private final PayCustomerRepository customerRepository;

    public StripeProcessor(String apiKey, String webhookSecret, PayCustomerRepository customerRepository) {
        com.stripe.Stripe.apiKey = apiKey;
        this.webhookSecret = webhookSecret;
        this.customerRepository = customerRepository;
    }

    @Override
    public String name() {
        return "stripe";
    }

    @Override
    public PayCustomer createCustomer(CustomerParams params) {
        try {
            Customer stripeCustomer = Customer.create(CustomerCreateParams.builder()
                    .setEmail(params.email())
                    .setName(params.name())
                    .putMetadata("ownerType", params.ownerType())
                    .putMetadata("ownerId", params.ownerId())
                    .build());

            PayCustomer customer = new PayCustomer(
                    params.ownerType(), params.ownerId(), name(), stripeCustomer.getId());
            return customerRepository.save(customer);
        } catch (StripeException e) {
            throw new StripeOperationException("Failed to create Stripe customer", e);
        }
    }

    @Override
    public PayCustomer findOrCreateCustomer(CustomerParams params) {
        return customerRepository
                .findByOwnerTypeAndOwnerIdAndProcessor(params.ownerType(), params.ownerId(), name())
                .orElseGet(() -> createCustomer(params));
    }

    @Override
    public PayCharge charge(PayCustomer customer, ChargeParams params) {
        try {
            PaymentIntentCreateParams.Builder builder = PaymentIntentCreateParams.builder()
                    .setCustomer(customer.getProcessorId())
                    .setAmount(params.amount().cents())
                    .setCurrency(params.amount().currency().getCurrencyCode().toLowerCase())
                    .setDescription(params.description())
                    .setConfirm(true);

            if (params.paymentMethodId() != null) {
                builder.setPaymentMethod(params.paymentMethodId());
            }
            if (params.offSession()) {
                builder.setOffSession(true);
            }

            PaymentIntent intent = PaymentIntent.create(builder.build());

            PayCharge.ChargeStatus status = switch (intent.getStatus()) {
                case "succeeded" -> PayCharge.ChargeStatus.SUCCEEDED;
                case "requires_payment_method", "canceled" -> PayCharge.ChargeStatus.FAILED;
                default -> PayCharge.ChargeStatus.PENDING;
            };

            return new PayCharge(customer, intent.getId(), params.amount(), status);
        } catch (StripeException e) {
            throw new StripeOperationException("Failed to create charge", e);
        }
    }

    @Override
    public PayCharge refund(PayCharge charge, RefundParams params) {
        try {
            RefundCreateParams.Builder builder = RefundCreateParams.builder()
                    .setPaymentIntent(charge.getProcessorId());
            if (params.amount() != null) {
                builder.setAmount(params.amount().cents());
            }
            Refund.create(builder.build());
            charge.applyRefund(params.amount() != null ? params.amount() : charge.getAmount());
            charge.setStatus(charge.getAmountRefunded().cents() >= charge.getAmount().cents()
                    ? PayCharge.ChargeStatus.REFUNDED
                    : PayCharge.ChargeStatus.PARTIALLY_REFUNDED);
            return charge;
        } catch (StripeException e) {
            throw new StripeOperationException("Failed to refund charge", e);
        }
    }

    @Override
    public PaySubscription subscribe(PayCustomer customer, SubscriptionParams params) {
        try {
            SubscriptionCreateParams.Builder builder = SubscriptionCreateParams.builder()
                    .setCustomer(customer.getProcessorId())
                    .addItem(SubscriptionCreateParams.Item.builder()
                            .setPrice(params.priceId())
                            .build());

            if (params.trialDays() != null) {
                builder.setTrialPeriodDays(Long.valueOf(params.trialDays()));
            }
            if (params.paymentMethodId() != null) {
                builder.setDefaultPaymentMethod(params.paymentMethodId());
            }

            Subscription sub = Subscription.create(builder.build());

            PaySubscription subscription = new PaySubscription(
                    customer, sub.getId(), params.priceId(), params.name(), mapStatus(sub.getStatus()));
            // stripe-java 33.x: the billing period moved from Subscription to its items.
            if (sub.getItems() != null && sub.getItems().getData() != null
                    && !sub.getItems().getData().isEmpty()) {
                Long periodEnd = sub.getItems().getData().get(0).getCurrentPeriodEnd();
                if (periodEnd != null) {
                    subscription.setCurrentPeriodEnd(Instant.ofEpochSecond(periodEnd));
                }
            }
            if (sub.getTrialEnd() != null) {
                subscription.setTrialEndsAt(Instant.ofEpochSecond(sub.getTrialEnd()));
            }
            return subscription;
        } catch (StripeException e) {
            throw new StripeOperationException("Failed to create subscription", e);
        }
    }

    @Override
    public PaySubscription cancelSubscription(PaySubscription subscription, boolean atPeriodEnd) {
        try {
            Subscription sub = Subscription.retrieve(subscription.getProcessorId());
            if (atPeriodEnd) {
                sub.update(SubscriptionUpdateParams.builder().setCancelAtPeriodEnd(true).build());
                subscription.setCancelAtPeriodEnd(true);
            } else {
                sub.cancel();
                subscription.setStatus(PaySubscription.SubscriptionStatus.CANCELED);
                subscription.setEndedAt(Instant.now());
            }
            return subscription;
        } catch (StripeException e) {
            throw new StripeOperationException("Failed to cancel subscription", e);
        }
    }

    @Override
    public PaySubscription swapPlan(PaySubscription subscription, String newPriceId) {
        try {
            Subscription sub = Subscription.retrieve(subscription.getProcessorId());
            String itemId = sub.getItems().getData().get(0).getId();

            sub.update(SubscriptionUpdateParams.builder()
                    .addItem(SubscriptionUpdateParams.Item.builder()
                            .setId(itemId)
                            .setPrice(newPriceId)
                            .build())
                    .build());

            subscription.setPriceId(newPriceId);
            return subscription;
        } catch (StripeException e) {
            throw new StripeOperationException("Failed to swap subscription plan", e);
        }
    }

    @Override
    public PayWebhookEvent parseWebhook(String rawBody, String signatureHeader) {
        Event event;
        try {
            event = Webhook.constructEvent(rawBody, signatureHeader, webhookSecret);
        } catch (SignatureVerificationException e) {
            throw new InvalidWebhookException("Stripe webhook signature verification failed", e);
        }

        Map<String, Object> data = new HashMap<>();
        PayWebhookEvent.Type type = switch (event.getType()) {
            case "payment_intent.succeeded" -> {
                data.put("chargeId", extractObjectId(event));
                yield PayWebhookEvent.Type.CHARGE_SUCCEEDED;
            }
            case "payment_intent.payment_failed" -> {
                data.put("chargeId", extractObjectId(event));
                yield PayWebhookEvent.Type.CHARGE_FAILED;
            }
            case "charge.refunded" -> {
                data.put("chargeId", extractObjectId(event));
                yield PayWebhookEvent.Type.CHARGE_REFUNDED;
            }
            case "customer.subscription.created" -> {
                data.put("subscriptionId", extractObjectId(event));
                yield PayWebhookEvent.Type.SUBSCRIPTION_CREATED;
            }
            case "customer.subscription.updated" -> {
                data.put("subscriptionId", extractObjectId(event));
                yield PayWebhookEvent.Type.SUBSCRIPTION_UPDATED;
            }
            case "customer.subscription.deleted" -> {
                data.put("subscriptionId", extractObjectId(event));
                yield PayWebhookEvent.Type.SUBSCRIPTION_CANCELED;
            }
            case "customer.subscription.trial_will_end" -> {
                data.put("subscriptionId", extractObjectId(event));
                yield PayWebhookEvent.Type.SUBSCRIPTION_TRIAL_WILL_END;
            }
            default -> {
                log.debug("Unhandled Stripe event type: {}", event.getType());
                yield PayWebhookEvent.Type.UNKNOWN;
            }
        };

        return new PayWebhookEvent(name(), event.getId(), type, Instant.ofEpochSecond(event.getCreated()), data);
    }

    /**
     * NOTE: this is deliberately the simplest possible extraction and is the
     * first thing to harden. Depending on your installed stripe-java version,
     * {@code Event.getDataObjectDeserializer()} may fail to deserialize into a
     * typed object if the event was generated by a newer Stripe API version than
     * the one pinned in this SDK. In that case, fall back to parsing
     * {@code event.getData().getObject()} raw JSON with Gson directly and pulling
     * the "id" field. See Stripe's "webhook events cheat sheet" for the current
     * recommended pattern for your pinned stripe-java version.
     */
    private String extractObjectId(Event event) {
        return event.getDataObjectDeserializer()
                .getObject()
                .map(o -> o instanceof HasId hasId ? hasId.getId() : null)
                .orElse(null);
    }

    private PaySubscription.SubscriptionStatus mapStatus(String stripeStatus) {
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
}
