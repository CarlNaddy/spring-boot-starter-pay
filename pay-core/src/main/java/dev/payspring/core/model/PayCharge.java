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
@Table(name = "pay_charges")
public class PayCharge {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "pay_customer_id")
    private PayCustomer customer;

    @Column(nullable = false)
    private String processorId;

    @Column(nullable = false)
    private long amountCents;

    @Column(nullable = false)
    private String currency;

    private long amountRefundedCents;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChargeStatus status;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected PayCharge() {
        // JPA
    }

    public PayCharge(PayCustomer customer, String processorId, Money amount, ChargeStatus status) {
        this.customer = customer;
        this.processorId = processorId;
        this.amountCents = amount.cents();
        this.currency = amount.currency().getCurrencyCode();
        this.status = status;
    }

    public UUID getId() { return id; }
    public PayCustomer getCustomer() { return customer; }
    public String getProcessorId() { return processorId; }
    public Money getAmount() { return Money.ofCents(amountCents, currency); }
    public Money getAmountRefunded() { return Money.ofCents(amountRefundedCents, currency); }
    public void applyRefund(Money amount) { this.amountRefundedCents += amount.cents(); }
    public ChargeStatus getStatus() { return status; }
    public void setStatus(ChargeStatus status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }

    public enum ChargeStatus { PENDING, SUCCEEDED, FAILED, REFUNDED, PARTIALLY_REFUNDED }
}
