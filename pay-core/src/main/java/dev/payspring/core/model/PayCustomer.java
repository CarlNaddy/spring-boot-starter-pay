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

/**
 * Represents a customer record on a payment processor, linked back to some
 * "owner" in the host application (a User, an Account/Team, etc).
 *
 * <p>Mirrors Pay's polymorphic {@code pay_customers} table: rather than a
 * hard foreign key to a single User entity, we store {@code ownerType} +
 * {@code ownerId} so this module never needs to know your domain's user model.
 * Provide a repository-level helper in your app to resolve the owner if needed.</p>
 */
@Entity
@Table(name = "pay_customers", indexes = {
        @Index(name = "idx_pay_customers_owner", columnList = "ownerType, ownerId"),
        @Index(name = "idx_pay_customers_processor_id", columnList = "processor, processorId", unique = true)
})
public class PayCustomer {

    @Id
    @GeneratedValue
    private UUID id;

    /** Fully qualified class name or a short discriminator, e.g. "User" or "Team". */
    @Column(nullable = false)
    private String ownerType;

    @Column(nullable = false)
    private String ownerId;

    /** e.g. "stripe", "paddle" */
    @Column(nullable = false)
    private String processor;

    /** The ID assigned by the processor, e.g. Stripe's cus_xxx */
    @Column(nullable = false)
    private String processorId;

    private String defaultPaymentMethodId;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected PayCustomer() {
        // JPA
    }

    public PayCustomer(String ownerType, String ownerId, String processor, String processorId) {
        this.ownerType = ownerType;
        this.ownerId = ownerId;
        this.processor = processor;
        this.processorId = processorId;
    }

    public UUID getId() { return id; }
    public String getOwnerType() { return ownerType; }
    public String getOwnerId() { return ownerId; }
    public String getProcessor() { return processor; }
    public String getProcessorId() { return processorId; }
    public String getDefaultPaymentMethodId() { return defaultPaymentMethodId; }
    public void setDefaultPaymentMethodId(String id) { this.defaultPaymentMethodId = id; }
    public Instant getCreatedAt() { return createdAt; }
}
