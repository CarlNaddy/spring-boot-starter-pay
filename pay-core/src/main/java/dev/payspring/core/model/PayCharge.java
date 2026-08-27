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
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

/**
 * A one-off or invoice-driven charge on a processor. State transitions run
 * through {@link ChargeStatus}; {@link #applyRefund(Money)} keeps the status
 * consistent as refunds accumulate.
 *
 * <p>Card details ({@code cardBrand}, {@code cardLast4}, …) are snapshotted onto
 * the charge because the originating payment method can be deleted later.
 * {@link #getClientSecret()} is transient — populated only when the status is
 * {@link ChargeStatus#REQUIRES_ACTION} so the frontend can complete SCA.</p>
 */
@Entity
@Table(name = "pay_charges", indexes = {
        @Index(name = "idx_pay_charges_processor_id", columnList = "processor_id", unique = true)
})
public class PayCharge {

    /** Lifecycle of a charge. */
    public enum ChargeStatus {
        REQUIRES_ACTION, SUCCEEDED, FAILED, REFUNDED, PARTIALLY_REFUNDED
    }

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "pay_customer_id", nullable = false)
    private PayCustomer customer;

    @Column(name = "processor_id", nullable = false)
    private String processorId;

    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Column(name = "amount_refunded_cents", nullable = false)
    private long amountRefundedCents;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ChargeStatus status;

    @Column(name = "failure_code")
    private String failureCode;

    @Column(name = "failure_message")
    private String failureMessage;

    @ManyToOne
    @JoinColumn(name = "payment_method_id")
    private PayPaymentMethod paymentMethod;

    @Column(name = "card_brand")
    private String cardBrand;

    @Column(name = "card_last4", length = 4)
    private String cardLast4;

    @Column(name = "card_exp_month")
    private Integer cardExpMonth;

    @Column(name = "card_exp_year")
    private Integer cardExpYear;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, String> metadata = new HashMap<>();

    @Column(name = "last_event_at")
    private Instant lastEventAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    /** Provider client secret for completing SCA; never persisted. */
    @Transient
    private String clientSecret;

    protected PayCharge() {
        // for JPA
    }

    public PayCharge(PayCustomer customer, String processorId, Money amount, ChargeStatus status) {
        this.customer = customer;
        this.processorId = processorId;
        this.amountCents = amount.minorUnits();
        this.currency = amount.currency().getCurrencyCode();
        this.status = status;
    }

    /**
     * Record a (full or partial) refund of {@code amount} and move the status to
     * {@link ChargeStatus#REFUNDED} once the cumulative refund reaches the charge
     * amount, otherwise {@link ChargeStatus#PARTIALLY_REFUNDED}.
     */
    public void applyRefund(Money amount) {
        this.amountRefundedCents += amount.minorUnits();
        this.status = amountRefundedCents >= amountCents
                ? ChargeStatus.REFUNDED
                : ChargeStatus.PARTIALLY_REFUNDED;
    }

    public UUID getId() {
        return id;
    }

    public PayCustomer getCustomer() {
        return customer;
    }

    public String getProcessorId() {
        return processorId;
    }

    public Money getAmount() {
        return Money.of(amountCents, currency);
    }

    public Money getAmountRefunded() {
        return Money.of(amountRefundedCents, currency);
    }

    public ChargeStatus getStatus() {
        return status;
    }

    public void setStatus(ChargeStatus status) {
        this.status = status;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public void setFailureCode(String failureCode) {
        this.failureCode = failureCode;
    }

    public String getFailureMessage() {
        return failureMessage;
    }

    public void setFailureMessage(String failureMessage) {
        this.failureMessage = failureMessage;
    }

    public PayPaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PayPaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public String getCardBrand() {
        return cardBrand;
    }

    public void setCardBrand(String cardBrand) {
        this.cardBrand = cardBrand;
    }

    public String getCardLast4() {
        return cardLast4;
    }

    public void setCardLast4(String cardLast4) {
        this.cardLast4 = cardLast4;
    }

    public Integer getCardExpMonth() {
        return cardExpMonth;
    }

    public void setCardExpMonth(Integer cardExpMonth) {
        this.cardExpMonth = cardExpMonth;
    }

    public Integer getCardExpYear() {
        return cardExpYear;
    }

    public void setCardExpYear(Integer cardExpYear) {
        this.cardExpYear = cardExpYear;
    }

    public Map<String, String> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, String> metadata) {
        this.metadata = metadata == null ? new HashMap<>() : metadata;
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret;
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
        return o instanceof PayCharge other && id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return PayCharge.class.hashCode();
    }
}
