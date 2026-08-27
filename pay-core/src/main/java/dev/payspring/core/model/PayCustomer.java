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
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

/**
 * A customer record on a payment processor, linked back to some "owner" in the
 * host application (a {@code User}, a {@code Team}, an {@code Account}, …).
 *
 * <p>Ownership is polymorphic: instead of a foreign key to one concrete user
 * entity, an ({@code ownerType}, {@code ownerId}) string pair is stored, so this
 * module never needs to know the host's domain model. {@code ownerId} is a
 * string, so any primary-key type (UUID, long, …) works.</p>
 *
 * <p>The pair ({@code processor}, {@code processorId}) is unique — one customer
 * record per owner per processor.</p>
 */
@Entity
@Table(name = "pay_customers", indexes = {
        @Index(name = "idx_pay_customers_owner", columnList = "owner_type, owner_id"),
        @Index(name = "idx_pay_customers_processor_id", columnList = "processor, processor_id", unique = true)
})
public class PayCustomer {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    /** Short discriminator or FQCN for the owning entity, e.g. {@code "User"} or {@code "PayTeam"}. */
    @Column(name = "owner_type", nullable = false)
    private String ownerType;

    /** The owner's primary key rendered as a string. */
    @Column(name = "owner_id", nullable = false)
    private String ownerId;

    /** Processor key, e.g. {@code "stripe"} or {@code "fake"}. */
    @Column(nullable = false)
    private String processor;

    /** The id assigned by the processor, e.g. Stripe's {@code cus_...}. */
    @Column(name = "processor_id", nullable = false)
    private String processorId;

    private String email;

    private String name;

    /** ISO-4217 code of the customer's default settlement currency, or {@code null}. */
    private String currency;

    /** The processor id of the customer's default payment method, or {@code null}. */
    @Column(name = "default_payment_method_id")
    private String defaultPaymentMethodId;

    /** Free-form key/value metadata, persisted as a JSON column. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, String> metadata = new HashMap<>();

    /** Time of the newest processor event already reflected in this row (webhook stale-guard). */
    @Column(name = "last_event_at")
    private Instant lastEventAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected PayCustomer() {
        // for JPA
    }

    public PayCustomer(String ownerType, String ownerId, String processor, String processorId) {
        this.ownerType = ownerType;
        this.ownerId = ownerId;
        this.processor = processor;
        this.processorId = processorId;
    }

    public UUID getId() {
        return id;
    }

    public String getOwnerType() {
        return ownerType;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public String getProcessor() {
        return processor;
    }

    public String getProcessorId() {
        return processorId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getDefaultPaymentMethodId() {
        return defaultPaymentMethodId;
    }

    public void setDefaultPaymentMethodId(String defaultPaymentMethodId) {
        this.defaultPaymentMethodId = defaultPaymentMethodId;
    }

    public Map<String, String> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, String> metadata) {
        this.metadata = metadata == null ? new HashMap<>() : metadata;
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
        return o instanceof PayCustomer other && id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return PayCustomer.class.hashCode();
    }
}
