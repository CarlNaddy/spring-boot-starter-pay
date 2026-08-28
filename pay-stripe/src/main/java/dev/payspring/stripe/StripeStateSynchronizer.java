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
import com.stripe.model.Invoice;
import com.stripe.model.PaymentIntent;
import com.stripe.model.PaymentMethod;
import com.stripe.model.SetupIntent;
import com.stripe.model.Subscription;
import com.stripe.param.PaymentIntentRetrieveParams;
import com.stripe.param.SubscriptionRetrieveParams;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.model.PayPaymentMethod;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import dev.payspring.core.sync.PayStateSynchronizer;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stripe implementation of {@link PayStateSynchronizer}. For each webhook it
 * re-fetches the authoritative object from Stripe by id (the webhook only carries
 * ids) and upserts the matching {@code pay-core} entity through
 * {@link StripeSyncMapper} — the same mapper the mutating SPI methods use, so a
 * row written by a webhook and a row written by {@code subscribe()} have the
 * identical field set.
 *
 * <p>Order-safe: before fetching, an event older than the local row's
 * {@code lastEventAt} is dropped as {@link SyncOutcome#SKIPPED_STALE}. On a write
 * the mapper advances {@code lastEventAt} to the event's {@code occurredAt}.</p>
 */
public class StripeStateSynchronizer implements PayStateSynchronizer {

    private static final Logger log = LoggerFactory.getLogger(StripeStateSynchronizer.class);

    private final StripeClient client;
    private final StripeSyncMapper mapper;
    private final StripeErrorTranslator errors;
    private final PaySubscriptionRepository subscriptions;
    private final PayChargeRepository charges;
    private final PayInvoiceRepository invoices;
    private final PayPaymentMethodRepository paymentMethods;
    private final PayCustomerRepository customers;

    public StripeStateSynchronizer(StripeClient client, StripeSyncMapper mapper,
            StripeErrorTranslator errors, PaySubscriptionRepository subscriptions,
            PayChargeRepository charges, PayInvoiceRepository invoices,
            PayPaymentMethodRepository paymentMethods, PayCustomerRepository customers) {
        this.client = client;
        this.mapper = mapper;
        this.errors = errors;
        this.subscriptions = subscriptions;
        this.charges = charges;
        this.invoices = invoices;
        this.paymentMethods = paymentMethods;
        this.customers = customers;
    }

    @Override
    public SyncOutcome sync(PayWebhookEvent event) {
        try {
            return switch (event.type()) {
                case SUBSCRIPTION_CREATED, SUBSCRIPTION_UPDATED, SUBSCRIPTION_CANCELED,
                        SUBSCRIPTION_TRIAL_WILL_END -> syncSubscription(event);
                case CHARGE_SUCCEEDED, CHARGE_FAILED -> syncChargeFromIntent(event);
                case CHARGE_REFUNDED, CHARGE_DISPUTE_CREATED -> syncChargeFromCharge(event);
                case INVOICE_PAID, INVOICE_PAYMENT_FAILED, INVOICE_FINALIZED -> syncInvoice(event);
                case PAYMENT_METHOD_ATTACHED, PAYMENT_METHOD_UPDATED -> syncPaymentMethod(event);
                case PAYMENT_METHOD_DETACHED -> detachPaymentMethod(event);
                case CHECKOUT_COMPLETED -> syncCheckout(event);
                case CUSTOMER_UPDATED -> syncCustomer(event);
                case CUSTOMER_DELETED -> deleteCustomer(event);
                case UNKNOWN -> event.id(PayWebhookEvent.CHARGE_ID) != null
                        ? syncChargeFromIntent(event)
                        : SyncOutcome.SKIPPED_UNMAPPED;
            };
        } catch (StripeException e) {
            throw errors.translate(e);
        }
    }

    private SyncOutcome syncSubscription(PayWebhookEvent event) throws StripeException {
        String id = event.id(PayWebhookEvent.SUBSCRIPTION_ID);
        if (id == null) {
            return SyncOutcome.SKIPPED_UNMAPPED;
        }
        PaySubscription existing = subscriptions.findByProcessorId(id).orElse(null);
        if (stale(existing == null ? null : existing.getLastEventAt(), event.occurredAt())) {
            return SyncOutcome.SKIPPED_STALE;
        }
        Subscription subscription = client.v1().subscriptions().retrieve(id,
                SubscriptionRetrieveParams.builder().addExpand("items").build());
        String name = existing != null ? existing.getName() : null;
        PaySubscription row = mapper.upsertSubscription(subscription, null, name, event.occurredAt());
        return outcome(existing, row);
    }

    private SyncOutcome syncChargeFromIntent(PayWebhookEvent event) throws StripeException {
        String id = event.id(PayWebhookEvent.CHARGE_ID);
        if (id == null) {
            return SyncOutcome.SKIPPED_UNMAPPED;
        }
        PayCharge existing = charges.findByProcessorId(id).orElse(null);
        if (stale(existing == null ? null : existing.getLastEventAt(), event.occurredAt())) {
            return SyncOutcome.SKIPPED_STALE;
        }
        PaymentIntent intent = client.v1().paymentIntents().retrieve(id,
                PaymentIntentRetrieveParams.builder()
                        .addExpand("latest_charge").addExpand("payment_method").build());
        PayCharge row = mapper.upsertCharge(intent, null, event.occurredAt());
        return outcome(existing, row);
    }

    private SyncOutcome syncChargeFromCharge(PayWebhookEvent event) throws StripeException {
        String id = event.id(PayWebhookEvent.CHARGE_ID);
        if (id == null) {
            return SyncOutcome.SKIPPED_UNMAPPED;
        }
        PayCharge existing = charges.findByProcessorId(id).orElse(null);
        if (stale(existing == null ? null : existing.getLastEventAt(), event.occurredAt())) {
            return SyncOutcome.SKIPPED_STALE;
        }
        PaymentIntent intent = client.v1().paymentIntents().retrieve(id,
                PaymentIntentRetrieveParams.builder().addExpand("latest_charge").build());
        PayCharge row = intent.getLatestChargeObject() != null
                ? mapper.upsertCharge(intent.getLatestChargeObject(), null, event.occurredAt())
                : mapper.upsertCharge(intent, null, event.occurredAt());
        return outcome(existing, row);
    }

    private SyncOutcome syncInvoice(PayWebhookEvent event) throws StripeException {
        String id = event.id(PayWebhookEvent.INVOICE_ID);
        if (id == null) {
            return SyncOutcome.SKIPPED_UNMAPPED;
        }
        PayInvoice existing = invoices.findByProcessorId(id).orElse(null);
        if (stale(existing == null ? null : existing.getLastEventAt(), event.occurredAt())) {
            return SyncOutcome.SKIPPED_STALE;
        }
        Invoice invoice = client.v1().invoices().retrieve(id);
        PayInvoice row = mapper.upsertInvoice(invoice, null, event.occurredAt());
        return outcome(existing, row);
    }

    private SyncOutcome syncPaymentMethod(PayWebhookEvent event) throws StripeException {
        String id = event.id(PayWebhookEvent.PAYMENT_METHOD_ID);
        if (id == null) {
            return SyncOutcome.SKIPPED_UNMAPPED;
        }
        PayPaymentMethod existing = paymentMethods.findByProcessorId(id).orElse(null);
        if (stale(existing == null ? null : existing.getLastEventAt(), event.occurredAt())) {
            return SyncOutcome.SKIPPED_STALE;
        }
        PaymentMethod paymentMethod = client.v1().paymentMethods().retrieve(id);
        PayPaymentMethod row = mapper.upsertPaymentMethod(paymentMethod, null, event.occurredAt());
        return outcome(existing, row);
    }

    private SyncOutcome detachPaymentMethod(PayWebhookEvent event) {
        String id = event.id(PayWebhookEvent.PAYMENT_METHOD_ID);
        if (id == null) {
            return SyncOutcome.SKIPPED_UNMAPPED;
        }
        PayPaymentMethod existing = paymentMethods.findByProcessorId(id).orElse(null);
        if (existing == null) {
            return SyncOutcome.NOT_FOUND;
        }
        if (stale(existing.getLastEventAt(), event.occurredAt())) {
            return SyncOutcome.SKIPPED_STALE;
        }
        paymentMethods.delete(existing);
        return SyncOutcome.UPDATED;
    }

    private SyncOutcome syncCustomer(PayWebhookEvent event) throws StripeException {
        String id = event.id(PayWebhookEvent.CUSTOMER_ID);
        if (id == null) {
            return SyncOutcome.SKIPPED_UNMAPPED;
        }
        PayCustomer existing = customers.findByProcessorAndProcessorId("stripe", id).orElse(null);
        if (stale(existing == null ? null : existing.getLastEventAt(), event.occurredAt())) {
            return SyncOutcome.SKIPPED_STALE;
        }
        PayCustomer row = mapper.upsertCustomer(client.v1().customers().retrieve(id), event.occurredAt());
        return row == null ? SyncOutcome.NOT_FOUND : SyncOutcome.UPDATED;
    }

    private SyncOutcome syncCheckout(PayWebhookEvent event) throws StripeException {
        String sessionId = event.id(PayWebhookEvent.CHECKOUT_SESSION_ID);
        if (sessionId == null) {
            return SyncOutcome.SKIPPED_UNMAPPED;
        }
        com.stripe.model.checkout.Session session =
                client.v1().checkout().sessions().retrieve(sessionId);
        PayCustomer owner = session.getCustomer() == null ? null
                : customers.findByProcessorAndProcessorId("stripe", session.getCustomer()).orElse(null);
        if (owner == null) {
            return SyncOutcome.NOT_FOUND;
        }

        if (session.getSubscription() != null) {
            PaySubscription existing = subscriptions.findByProcessorId(session.getSubscription()).orElse(null);
            Subscription subscription = client.v1().subscriptions().retrieve(session.getSubscription(),
                    SubscriptionRetrieveParams.builder().addExpand("items").build());
            PaySubscription row = mapper.upsertSubscription(subscription, owner,
                    existing != null ? existing.getName() : "default", event.occurredAt());
            return outcome(existing, row);
        }
        if (session.getPaymentIntent() != null) {
            PayCharge existing = charges.findByProcessorId(session.getPaymentIntent()).orElse(null);
            PaymentIntent intent = client.v1().paymentIntents().retrieve(session.getPaymentIntent(),
                    PaymentIntentRetrieveParams.builder()
                            .addExpand("latest_charge").addExpand("payment_method").build());
            PayCharge row = mapper.upsertCharge(intent, owner, event.occurredAt());
            return outcome(existing, row);
        }
        if (session.getSetupIntent() != null) {
            SetupIntent setupIntent = client.v1().setupIntents().retrieve(session.getSetupIntent());
            if (setupIntent.getPaymentMethod() == null) {
                return SyncOutcome.SKIPPED_UNMAPPED;
            }
            PayPaymentMethod existing =
                    paymentMethods.findByProcessorId(setupIntent.getPaymentMethod()).orElse(null);
            PaymentMethod paymentMethod =
                    client.v1().paymentMethods().retrieve(setupIntent.getPaymentMethod());
            PayPaymentMethod row = mapper.upsertPaymentMethod(paymentMethod, owner, event.occurredAt());
            if (row != null) {
                row.setDefault(true);
                paymentMethods.save(row);
                owner.setDefaultPaymentMethodId(row.getProcessorId());
                customers.save(owner);
            }
            return outcome(existing, row);
        }
        return SyncOutcome.SKIPPED_UNMAPPED;
    }

    private SyncOutcome deleteCustomer(PayWebhookEvent event) {
        String id = event.id(PayWebhookEvent.CUSTOMER_ID);
        if (id == null) {
            return SyncOutcome.SKIPPED_UNMAPPED;
        }
        PayCustomer row = mapper.markCustomerDeleted(id, event.occurredAt());
        if (row == null) {
            log.info("customer.deleted for untracked Stripe customer {}", id);
            return SyncOutcome.NOT_FOUND;
        }
        return SyncOutcome.UPDATED;
    }

    private static boolean stale(Instant lastEventAt, Instant occurredAt) {
        return lastEventAt != null && occurredAt != null && occurredAt.isBefore(lastEventAt);
    }

    private static SyncOutcome outcome(Object existing, Object row) {
        if (row == null) {
            return SyncOutcome.NOT_FOUND;
        }
        return existing == null ? SyncOutcome.CREATED : SyncOutcome.UPDATED;
    }
}
