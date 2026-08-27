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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

/**
 * One row per inbound webhook delivery. The unique {@code (processor,
 * processorEventId)} constraint is the deduplication key that makes webhook
 * replay safe: a redelivery collides on insert instead of being processed twice.
 *
 * <p>{@code payload} keeps the raw provider JSON for replay/debugging and is
 * sensitive data at rest — restrict access accordingly.</p>
 */
@Entity
@Table(name = "pay_webhook_event_log", uniqueConstraints = {
        @UniqueConstraint(name = "uq_pay_webhook_event_log_processor_event",
                columnNames = {"processor", "processor_event_id"})
})
public class PayWebhookEventLog {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(nullable = false)
    private String processor;

    @Column(name = "processor_event_id", nullable = false)
    private String processorEventId;

    @Column(nullable = false)
    private String type;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String payload;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt = Instant.now();

    @Column(name = "processed_at")
    private Instant processedAt;

    /** Time of the newest processor event this log entry's state sync consumed. */
    @Column(name = "synced_at")
    private Instant syncedAt;

    protected PayWebhookEventLog() {
        // for JPA
    }

    public PayWebhookEventLog(String processor, String processorEventId, String type, String payload) {
        this.processor = processor;
        this.processorEventId = processorEventId;
        this.type = type;
        this.payload = payload;
    }

    public UUID getId() {
        return id;
    }

    public String getProcessor() {
        return processor;
    }

    public String getProcessorEventId() {
        return processorEventId;
    }

    public String getType() {
        return type;
    }

    public String getPayload() {
        return payload;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }

    public void markProcessed(Instant at) {
        this.processedAt = at;
    }

    public Instant getSyncedAt() {
        return syncedAt;
    }

    public void setSyncedAt(Instant syncedAt) {
        this.syncedAt = syncedAt;
    }

    public boolean isProcessed() {
        return processedAt != null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        return o instanceof PayWebhookEventLog other && id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return PayWebhookEventLog.class.hashCode();
    }
}
