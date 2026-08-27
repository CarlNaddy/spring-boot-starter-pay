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
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * An invoice issued by the processor — either for a subscription period or a
 * one-off. {@code subscription} is nullable. {@code amountDue} / {@code amountPaid}
 * are stored in the invoice's own currency.
 */
@Entity
@Table(name = "pay_invoices", indexes = {
        @Index(name = "idx_pay_invoices_processor_id", columnList = "processor_id", unique = true)
})
public class PayInvoice {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "pay_customer_id", nullable = false)
    private PayCustomer customer;

    @ManyToOne
    @JoinColumn(name = "pay_subscription_id")
    private PaySubscription subscription;

    @Column(name = "processor_id", nullable = false)
    private String processorId;

    @Column(nullable = false)
    private String status;

    @Column(name = "amount_due_cents", nullable = false)
    private long amountDueCents;

    @Column(name = "amount_paid_cents", nullable = false)
    private long amountPaidCents;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "hosted_invoice_url")
    private String hostedInvoiceUrl;

    @Column(name = "period_start")
    private Instant periodStart;

    @Column(name = "period_end")
    private Instant periodEnd;

    @Column(name = "last_event_at")
    private Instant lastEventAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected PayInvoice() {
        // for JPA
    }

    public PayInvoice(PayCustomer customer, String processorId, String status,
            Money amountDue, Money amountPaid) {
        this.customer = customer;
        this.processorId = processorId;
        this.status = status;
        this.amountDueCents = amountDue.minorUnits();
        this.amountPaidCents = amountPaid.minorUnits();
        this.currency = amountDue.currency().getCurrencyCode();
    }

    public UUID getId() {
        return id;
    }

    public PayCustomer getCustomer() {
        return customer;
    }

    public PaySubscription getSubscription() {
        return subscription;
    }

    public void setSubscription(PaySubscription subscription) {
        this.subscription = subscription;
    }

    public String getProcessorId() {
        return processorId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Money getAmountDue() {
        return Money.of(amountDueCents, currency);
    }

    public void setAmountDue(Money amountDue) {
        this.amountDueCents = amountDue.minorUnits();
        this.currency = amountDue.currency().getCurrencyCode();
    }

    public Money getAmountPaid() {
        return Money.of(amountPaidCents, currency);
    }

    public void setAmountPaid(Money amountPaid) {
        this.amountPaidCents = amountPaid.minorUnits();
    }

    public String getHostedInvoiceUrl() {
        return hostedInvoiceUrl;
    }

    public void setHostedInvoiceUrl(String hostedInvoiceUrl) {
        this.hostedInvoiceUrl = hostedInvoiceUrl;
    }

    public Instant getPeriodStart() {
        return periodStart;
    }

    public void setPeriodStart(Instant periodStart) {
        this.periodStart = periodStart;
    }

    public Instant getPeriodEnd() {
        return periodEnd;
    }

    public void setPeriodEnd(Instant periodEnd) {
        this.periodEnd = periodEnd;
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
        return o instanceof PayInvoice other && id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return PayInvoice.class.hashCode();
    }
}
