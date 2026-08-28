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
package dev.payspring.admin.audit;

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
 * One append-only row per mutating admin action (refund, cancel, swap, resume,
 * pause, unpause, webhook-retry). It gives operators and auditors a trail
 * independent of the payment provider's own logs.
 *
 * <p>Backed by {@code pay_admin_audit_log}, whose migration ships in-jar under
 * {@code db/migration/pay_admin}. Rows are never updated or deleted by the module.</p>
 */
@Entity
@Table(name = "pay_admin_audit_log", indexes = {
        @Index(name = "idx_pay_admin_audit_log_target", columnList = "target_type, target_id"),
        @Index(name = "idx_pay_admin_audit_log_at", columnList = "at")
})
public class PayAdminAuditLog {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    /** {@code Authentication.getName()} of the operator who performed the action. */
    @Column(nullable = false)
    private String actor;

    /** Machine slug of the action, e.g. {@code "refund"}, {@code "subscription.swap"}, {@code "webhook.retry"}. */
    @Column(nullable = false, length = 60)
    private String action;

    /** Entity kind the action targeted, e.g. {@code "PayCharge"}. */
    @Column(name = "target_type", nullable = false, length = 60)
    private String targetType;

    /** Local id of the targeted entity. */
    @Column(name = "target_id", nullable = false)
    private String targetId;

    /** Free-form context (amounts, previous/next price ids, sync outcome), persisted as JSON. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, String> details = new HashMap<>();

    @Column(nullable = false)
    private Instant at = Instant.now();

    protected PayAdminAuditLog() {
        // for JPA
    }

    public PayAdminAuditLog(String actor, String action, String targetType, String targetId,
            Map<String, String> details) {
        this.actor = actor;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.details = details == null ? new HashMap<>() : new HashMap<>(details);
    }

    public UUID getId() {
        return id;
    }

    public String getActor() {
        return actor;
    }

    public String getAction() {
        return action;
    }

    public String getTargetType() {
        return targetType;
    }

    public String getTargetId() {
        return targetId;
    }

    public Map<String, String> getDetails() {
        return details;
    }

    public Instant getAt() {
        return at;
    }
}
