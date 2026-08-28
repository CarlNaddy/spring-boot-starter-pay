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
package dev.payspring.admin.action;

import dev.payspring.admin.PayAdminSettings;
import dev.payspring.admin.action.AdminActionException.Kind;
import dev.payspring.admin.audit.AdminAuditService;
import dev.payspring.core.event.PayEventDispatcher;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.PayWebhookEventLog;
import dev.payspring.core.model.RefundParams;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.PaymentProcessorRegistry;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import dev.payspring.core.repository.PayWebhookEventLogRepository;
import dev.payspring.core.sync.PayStateSynchronizer;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * The one place the admin UI mutates billing state. Every method:
 * <ol>
 *   <li>refuses when {@code pay.admin.read-only=true};</li>
 *   <li>loads the local entity (404 if absent);</li>
 *   <li>resolves the processor for that customer via
 *       {@link PaymentProcessorRegistry#forCustomer};</li>
 *   <li>calls the {@link PaymentProcessor} SPI (which persists the result);</li>
 *   <li>writes a {@code pay_admin_audit_log} row;</li>
 *   <li>returns a short flash message for the redirect.</li>
 * </ol>
 */
public class AdminActionService {

    private static final Logger log = LoggerFactory.getLogger(AdminActionService.class);

    private final PaymentProcessorRegistry registry;
    private final PayChargeRepository charges;
    private final PaySubscriptionRepository subscriptions;
    private final PayWebhookEventLogRepository webhookLog;
    private final PayStateSynchronizer synchronizer;
    private final PayEventDispatcher dispatcher;
    private final AdminAuditService audit;
    private final PayAdminSettings settings;

    public AdminActionService(PaymentProcessorRegistry registry, PayChargeRepository charges,
            PaySubscriptionRepository subscriptions, PayWebhookEventLogRepository webhookLog,
            PayStateSynchronizer synchronizer, PayEventDispatcher dispatcher, AdminAuditService audit,
            PayAdminSettings settings) {
        this.registry = registry;
        this.charges = charges;
        this.subscriptions = subscriptions;
        this.webhookLog = webhookLog;
        this.synchronizer = synchronizer;
        this.dispatcher = dispatcher;
        this.audit = audit;
        this.settings = settings;
    }

    // --- charges -----------------------------------------------------------

    /** @param amountMinor refund amount in minor units, or {@code null} for a full refund */
    @Transactional
    public String refund(UUID chargeId, Long amountMinor, String actor) {
        assertWritable();
        PayCharge charge = charges.findById(chargeId)
                .orElseThrow(() -> notFound("PayCharge", chargeId));
        PaymentProcessor processor = registry.forCustomer(charge.getCustomer());

        String currency = charge.getAmount().currency().getCurrencyCode();
        RefundParams params = amountMinor == null
                ? RefundParams.full()
                : new RefundParams(Money.of(amountMinor, currency), "admin");
        PayCharge refunded = processor.refund(charge, params);

        Map<String, String> details = new LinkedHashMap<>();
        details.put("amount", amountMinor == null ? "full" : String.valueOf(amountMinor));
        details.put("currency", currency);
        details.put("status", refunded.getStatus().name());
        details.put("amountRefunded", String.valueOf(refunded.getAmountRefunded().minorUnits()));
        audit.record(actor, "refund", "PayCharge", chargeId.toString(), details);
        return "Refund submitted for charge " + chargeId + " (now " + refunded.getStatus() + ")";
    }

    // --- subscriptions ---------------------------------------------------

    @Transactional
    public String cancelSubscription(UUID id, boolean atPeriodEnd, String actor) {
        assertWritable();
        PaySubscription sub = loadSubscription(id);
        PaySubscription updated = registry.forCustomer(sub.getCustomer())
                .cancelSubscription(sub, atPeriodEnd);
        audit.record(actor, "subscription.cancel", "PaySubscription", id.toString(),
                Map.of("atPeriodEnd", String.valueOf(atPeriodEnd), "status", updated.getStatus().name()));
        return "Subscription " + id + (atPeriodEnd ? " will cancel at period end" : " cancelled");
    }

    @Transactional
    public String swapPlan(UUID id, String newPriceId, String actor) {
        assertWritable();
        if (newPriceId == null || newPriceId.isBlank()) {
            throw new AdminActionException(Kind.INVALID_STATE, "A target price id is required to swap a plan");
        }
        PaySubscription sub = loadSubscription(id);
        String previous = sub.getPriceId();
        PaySubscription updated = registry.forCustomer(sub.getCustomer()).swapPlan(sub, newPriceId.trim());
        audit.record(actor, "subscription.swap", "PaySubscription", id.toString(),
                Map.of("fromPriceId", previous, "toPriceId", updated.getPriceId()));
        return "Subscription " + id + " swapped to " + updated.getPriceId();
    }

    @Transactional
    public String resume(UUID id, String actor) {
        assertWritable();
        PaySubscription sub = loadSubscription(id);
        PaySubscription updated = registry.forCustomer(sub.getCustomer()).resume(sub);
        audit.record(actor, "subscription.resume", "PaySubscription", id.toString(),
                Map.of("status", updated.getStatus().name()));
        return "Subscription " + id + " resumed";
    }

    @Transactional
    public String pause(UUID id, String actor) {
        assertWritable();
        PaySubscription sub = loadSubscription(id);
        PaySubscription updated = registry.forCustomer(sub.getCustomer()).pause(sub);
        audit.record(actor, "subscription.pause", "PaySubscription", id.toString(),
                Map.of("status", updated.getStatus().name()));
        return "Subscription " + id + " paused";
    }

    @Transactional
    public String unpause(UUID id, String actor) {
        assertWritable();
        PaySubscription sub = loadSubscription(id);
        PaySubscription updated = registry.forCustomer(sub.getCustomer()).unpause(sub);
        audit.record(actor, "subscription.unpause", "PaySubscription", id.toString(),
                Map.of("status", updated.getStatus().name()));
        return "Subscription " + id + " unpaused";
    }

    // --- webhooks ------------------------------------------------------

    /**
     * Re-run state sync + dispatch from a stored webhook payload. Safe to repeat:
     * the synchronizer is idempotent and order-guarded, and the dispatcher only
     * re-publishes events.
     */
    @Transactional
    public String retryWebhook(UUID logId, String actor) {
        assertWritable();
        PayWebhookEventLog entry = webhookLog.findById(logId)
                .orElseThrow(() -> notFound("PayWebhookEventLog", logId));
        PaymentProcessor processor = registry.find(entry.getProcessor()).orElseThrow(() ->
                new AdminActionException(Kind.INVALID_STATE,
                        "No processor named '" + entry.getProcessor() + "' is registered; cannot retry"));
        if (entry.getPayload() == null || entry.getPayload().isBlank()) {
            throw new AdminActionException(Kind.INVALID_STATE,
                    "Webhook " + logId + " has no stored payload to replay");
        }

        PayWebhookEvent event = processor.reparseStoredWebhook(entry.getPayload());
        PayStateSynchronizer.SyncOutcome outcome = synchronizer.sync(event);
        dispatcher.dispatch(event, entry.getPayload());
        entry.markProcessed(Instant.now());
        webhookLog.save(entry);

        audit.record(actor, "webhook.retry", "PayWebhookEventLog", logId.toString(),
                Map.of("processor", entry.getProcessor(), "type", entry.getType(),
                        "syncOutcome", outcome.name()));
        log.info("Admin {} retried webhook {} ({}/{}) — sync {}", actor, logId, entry.getProcessor(),
                entry.getType(), outcome);
        return "Webhook " + logId + " re-processed (sync " + outcome + ")";
    }

    // --- helpers -----------------------------------------------------

    private PaySubscription loadSubscription(UUID id) {
        return subscriptions.findById(id).orElseThrow(() -> notFound("PaySubscription", id));
    }

    private void assertWritable() {
        if (settings.readOnly()) {
            throw new AdminActionException(Kind.READ_ONLY,
                    "The admin UI is in read-only mode (pay.admin.read-only=true)");
        }
    }

    private static AdminActionException notFound(String type, UUID id) {
        return new AdminActionException(Kind.NOT_FOUND, type + " " + id + " was not found");
    }
}
