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
 * A stored payment method (card, bank account, …) belonging to a
 * {@link PayCustomer}. At most one per customer is {@code default}; the
 * application layer is responsible for clearing the flag on the previous default
 * when a new one is set.
 */
@Entity
@Table(name = "pay_payment_methods", indexes = {
        @Index(name = "idx_pay_payment_methods_processor_id", columnList = "processor_id", unique = true)
})
public class PayPaymentMethod {

    /** Broad payment-instrument category. */
    public enum PaymentMethodType {
        CARD, BANK_ACCOUNT, OTHER
    }

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "pay_customer_id", nullable = false)
    private PayCustomer customer;

    @Column(nullable = false)
    private String processor;

    @Column(name = "processor_id", nullable = false)
    private String processorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethodType type = PaymentMethodType.CARD;

    private String brand;

    @Column(length = 4)
    private String last4;

    @Column(name = "exp_month")
    private Integer expMonth;

    @Column(name = "exp_year")
    private Integer expYear;

    @Column(name = "is_default", nullable = false)
    private boolean isDefault;

    @Column(name = "last_event_at")
    private Instant lastEventAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected PayPaymentMethod() {
        // for JPA
    }

    public PayPaymentMethod(PayCustomer customer, String processor, String processorId, PaymentMethodType type) {
        this.customer = customer;
        this.processor = processor;
        this.processorId = processorId;
        this.type = type;
    }

    public UUID getId() {
        return id;
    }

    public PayCustomer getCustomer() {
        return customer;
    }

    public String getProcessor() {
        return processor;
    }

    public String getProcessorId() {
        return processorId;
    }

    public PaymentMethodType getType() {
        return type;
    }

    public void setType(PaymentMethodType type) {
        this.type = type;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getLast4() {
        return last4;
    }

    public void setLast4(String last4) {
        this.last4 = last4;
    }

    public Integer getExpMonth() {
        return expMonth;
    }

    public void setExpMonth(Integer expMonth) {
        this.expMonth = expMonth;
    }

    public Integer getExpYear() {
        return expYear;
    }

    public void setExpYear(Integer expYear) {
        this.expYear = expYear;
    }

    public boolean isDefault() {
        return isDefault;
    }

    public void setDefault(boolean isDefault) {
        this.isDefault = isDefault;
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
        return o instanceof PayPaymentMethod other && id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return PayPaymentMethod.class.hashCode();
    }
}
