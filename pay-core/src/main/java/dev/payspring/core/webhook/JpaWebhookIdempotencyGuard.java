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
package dev.payspring.core.webhook;

import dev.payspring.core.model.PayWebhookEventLog;
import dev.payspring.core.repository.PayWebhookEventLogRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link WebhookIdempotencyGuard} backed by {@link PayWebhookEventLog}. The unique
 * {@code (processor, processor_event_id)} constraint is the real guard:
 * {@link #markReceived} attempts an insert and treats a constraint violation as
 * "already received" rather than pre-checking with a {@code SELECT} (which
 * races two concurrent first deliveries).
 *
 * <p>{@link #markReceived} runs in its own transaction so a caught constraint
 * violation does not poison the caller's transaction.</p>
 */
public class JpaWebhookIdempotencyGuard implements WebhookIdempotencyGuard {

    private static final Logger log = LoggerFactory.getLogger(JpaWebhookIdempotencyGuard.class);

    private final PayWebhookEventLogRepository repository;

    public JpaWebhookIdempotencyGuard(PayWebhookEventLogRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean alreadyProcessed(String processor, String eventId) {
        return repository.findByProcessorAndProcessorEventId(processor, eventId)
                .map(PayWebhookEventLog::isProcessed)
                .orElse(false);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markReceived(String processor, String eventId, String type, String payload) {
        try {
            repository.saveAndFlush(new PayWebhookEventLog(processor, eventId, type, payload));
            return true;
        } catch (DataIntegrityViolationException e) {
            log.debug("Webhook {}/{} already received", processor, eventId);
            return false;
        }
    }

    @Override
    @Transactional
    public void markProcessed(String processor, String eventId) {
        Instant now = Instant.now();
        repository.findByProcessorAndProcessorEventId(processor, eventId).ifPresentOrElse(
                row -> {
                    row.markProcessed(now);
                    // In the webhook flow the state sync ran just before this call.
                    row.setSyncedAt(now);
                },
                () -> log.warn("markProcessed called for unknown webhook {}/{}", processor, eventId));
    }
}
