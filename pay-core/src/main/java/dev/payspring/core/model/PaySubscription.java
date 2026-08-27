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
package dev.payspring.core.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * A recurring subscription on a processor. The local row mirrors processor state;
 * after the first write the processor (via webhooks) is the source of truth.
 *
 * <p>{@code name} is a stable slug the host app chooses ("default", "pro", …) so
 * an app can hold more than one subscription per customer and reason about them
 * by role rather than by price id.</p>
 */
@Entity
@Table(name = "pay_subscriptions", indexes = {
        @Index(name = "idx_pay_subscriptions_processor_id", columnList = "processor_id", unique = true)
})
public class PaySubscription {

    /** Lifecycle of a subscription, aligned with the processor vocabulary. */
    public enum SubscriptionStatus {
        TRIALING, ACTIVE, PAST_DUE, CANCELED, UNPAID, INCOMPLETE, INCOMPLETE_EXPIRED, PAUSED
    }

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "pay_customer_id", nullable = false)
    private PayCustomer customer;

    @Column(name = "processor_id", nullable = false)
    private String processorId;

    @Column(name = "price_id", nullable = false)
    private String priceId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private long quantity = 1L;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SubscriptionStatus status;

    @Column(name = "current_period_start")
    private Instant currentPeriodStart;

    @Column(name = "current_period_end")
    private Instant currentPeriodEnd;

    @Column(name = "trial_ends_at")
    private Instant trialEndsAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "cancel_at_period_end", nullable = false)
    private boolean cancelAtPeriodEnd;

    @Column(name = "last_event_at")
    private Instant lastEventAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected PaySubscription() {
        // for JPA
    }

    public PaySubscription(PayCustomer customer, String processorId, String priceId,
            String name, SubscriptionStatus status) {
        this.customer = customer;
        this.processorId = processorId;
        this.priceId = priceId;
        this.name = name;
        this.status = status;
    }

    // --- derived state ---

    /** {@code true} while the subscription is usable (active or trialing). */
    public boolean active() {
        return status == SubscriptionStatus.ACTIVE || status == SubscriptionStatus.TRIALING;
    }

    /** {@code true} once the subscription has been cancelled outright. */
    public boolean canceled() {
        return status == SubscriptionStatus.CANCELED;
    }

    /** {@code true} if a trial is set and still running at {@code now}. */
    public boolean onTrial(Instant now) {
        return status == SubscriptionStatus.TRIALING
                && trialEndsAt != null
                && trialEndsAt.isAfter(now);
    }

    /**
     * {@code true} when the subscription is set to cancel at period end and that
     * period has not yet elapsed at {@code now} — i.e. access should continue for
     * now but the subscription is on its way out.
     */
    public boolean onGracePeriod(Instant now) {
        return cancelAtPeriodEnd
                && currentPeriodEnd != null
                && currentPeriodEnd.isAfter(now);
    }

    // --- accessors ---

    public UUID getId() {
        return id;
    }

    public PayCustomer getCustomer() {
        return customer;
    }

    public String getProcessorId() {
        return processorId;
    }

    public String getPriceId() {
        return priceId;
    }

    public void setPriceId(String priceId) {
        this.priceId = priceId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public long getQuantity() {
        return quantity;
    }

    public void setQuantity(long quantity) {
        this.quantity = quantity;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

    public void setStatus(SubscriptionStatus status) {
        this.status = status;
    }

    public Instant getCurrentPeriodStart() {
        return currentPeriodStart;
    }

    public void setCurrentPeriodStart(Instant currentPeriodStart) {
        this.currentPeriodStart = currentPeriodStart;
    }

    public Instant getCurrentPeriodEnd() {
        return currentPeriodEnd;
    }

    public void setCurrentPeriodEnd(Instant currentPeriodEnd) {
        this.currentPeriodEnd = currentPeriodEnd;
    }

    public Instant getTrialEndsAt() {
        return trialEndsAt;
    }

    public void setTrialEndsAt(Instant trialEndsAt) {
        this.trialEndsAt = trialEndsAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(Instant endedAt) {
        this.endedAt = endedAt;
    }

    public boolean isCancelAtPeriodEnd() {
        return cancelAtPeriodEnd;
    }

    public void setCancelAtPeriodEnd(boolean cancelAtPeriodEnd) {
        this.cancelAtPeriodEnd = cancelAtPeriodEnd;
    }

    public Instant getLastEventAt() {
        return lastEventAt;
    }

    public void setLastEventAt(Instant lastEventAt) {
        this.lastEventAt = lastEventAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        return o instanceof PaySubscription other && id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return PaySubscription.class.hashCode();
    }
}
