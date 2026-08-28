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
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link WebhookIdempotencyGuard} backed by {@link PayWebhookEventLog}.
 *
 * <p>{@link #markReceived} checks for an existing row first: a row that is
 * already <em>processed</em> means "duplicate — skip" ({@code false}); a row that
 * was received but never finished (a crash mid-dispatch) is allowed to run again
 * ({@code true}). Absent a row it inserts one; the unique
 * {@code (processor, processor_event_id)} index is the backstop for a genuine
 * race between two first deliveries.</p>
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
    @Transactional
    public boolean markReceived(String processor, String eventId, String type, String payload) {
        var existing = repository.findByProcessorAndProcessorEventId(processor, eventId);
        if (existing.isPresent()) {
            boolean processed = existing.get().isProcessed();
            if (processed) {
                log.debug("Webhook {}/{} already processed — skipping", processor, eventId);
            } else {
                log.debug("Webhook {}/{} was received but not finished — re-processing", processor, eventId);
            }
            return !processed;
        }
        try {
            repository.save(new PayWebhookEventLog(processor, eventId, type, payload));
            return true;
        } catch (DataIntegrityViolationException e) {
            // Lost a race with a concurrent first delivery; let the winner process it.
            log.debug("Webhook {}/{} received concurrently — skipping", processor, eventId);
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
