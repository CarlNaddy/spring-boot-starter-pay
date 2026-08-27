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

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pay_subscriptions")
public class PaySubscription {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "pay_customer_id")
    private PayCustomer customer;

    @Column(nullable = false)
    private String processorId;

    @Column(nullable = false)
    private String priceId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubscriptionStatus status;

    private Instant currentPeriodEnd;
    private Instant trialEndsAt;
    private Instant endedAt;
    private boolean cancelAtPeriodEnd;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected PaySubscription() {
        // JPA
    }

    public PaySubscription(PayCustomer customer, String processorId, String priceId,
                            String name, SubscriptionStatus status) {
        this.customer = customer;
        this.processorId = processorId;
        this.priceId = priceId;
        this.name = name;
        this.status = status;
    }

    public UUID getId() { return id; }
    public PayCustomer getCustomer() { return customer; }
    public String getProcessorId() { return processorId; }
    public String getPriceId() { return priceId; }
    public void setPriceId(String priceId) { this.priceId = priceId; }
    public String getName() { return name; }
    public SubscriptionStatus getStatus() { return status; }
    public void setStatus(SubscriptionStatus status) { this.status = status; }
    public Instant getCurrentPeriodEnd() { return currentPeriodEnd; }
    public void setCurrentPeriodEnd(Instant instant) { this.currentPeriodEnd = instant; }
    public Instant getTrialEndsAt() { return trialEndsAt; }
    public void setTrialEndsAt(Instant instant) { this.trialEndsAt = instant; }
    public Instant getEndedAt() { return endedAt; }
    public void setEndedAt(Instant instant) { this.endedAt = instant; }
    public boolean isCancelAtPeriodEnd() { return cancelAtPeriodEnd; }
    public void setCancelAtPeriodEnd(boolean value) { this.cancelAtPeriodEnd = value; }
    public Instant getCreatedAt() { return createdAt; }

    public boolean active() {
        return status == SubscriptionStatus.ACTIVE || status == SubscriptionStatus.TRIALING;
    }

    public boolean onTrial() {
        return status == SubscriptionStatus.TRIALING
                && trialEndsAt != null
                && trialEndsAt.isAfter(Instant.now());
    }

    public enum SubscriptionStatus {
        TRIALING, ACTIVE, PAST_DUE, CANCELED, UNPAID, INCOMPLETE, INCOMPLETE_EXPIRED, PAUSED
    }
}
