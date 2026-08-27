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
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * A local cache of a processor price/plan, populated by
 * {@code PaymentProcessor.syncPrice}. It lets the host app render prices and the
 * admin dashboard compute an approximate MRR without a live processor call.
 */
@Entity
@Table(name = "pay_prices", indexes = {
        @Index(name = "idx_pay_prices_processor_id", columnList = "processor, processor_id", unique = true)
})
public class PayPrice {

    /** Billing cadence of a price. */
    public enum PriceInterval {
        DAY, WEEK, MONTH, YEAR, ONE_TIME
    }

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(nullable = false)
    private String processor;

    @Column(name = "processor_id", nullable = false)
    private String processorId;

    @Column(name = "product_id")
    private String productId;

    @Column(name = "unit_amount_cents", nullable = false)
    private long unitAmountCents;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PriceInterval interval = PriceInterval.MONTH;

    @Column(name = "interval_count", nullable = false)
    private int intervalCount = 1;

    private String nickname;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "synced_at", nullable = false)
    private Instant syncedAt = Instant.now();

    protected PayPrice() {
        // for JPA
    }

    public PayPrice(String processor, String processorId, Money unitAmount, PriceInterval interval) {
        this.processor = processor;
        this.processorId = processorId;
        this.unitAmountCents = unitAmount.minorUnits();
        this.currency = unitAmount.currency().getCurrencyCode();
        this.interval = interval;
    }

    public UUID getId() {
        return id;
    }

    public String getProcessor() {
        return processor;
    }

    public String getProcessorId() {
        return processorId;
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
    }

    public Money getUnitAmount() {
        return Money.of(unitAmountCents, currency);
    }

    public void setUnitAmount(Money unitAmount) {
        this.unitAmountCents = unitAmount.minorUnits();
        this.currency = unitAmount.currency().getCurrencyCode();
    }

    public PriceInterval getInterval() {
        return interval;
    }

    public void setInterval(PriceInterval interval) {
        this.interval = interval;
    }

    public int getIntervalCount() {
        return intervalCount;
    }

    public void setIntervalCount(int intervalCount) {
        this.intervalCount = intervalCount;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getSyncedAt() {
        return syncedAt;
    }

    public void setSyncedAt(Instant syncedAt) {
        this.syncedAt = syncedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        return o instanceof PayPrice other && id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return PayPrice.class.hashCode();
    }
}
