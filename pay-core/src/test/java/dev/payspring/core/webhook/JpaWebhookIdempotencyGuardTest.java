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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.payspring.core.model.PayWebhookEventLog;
import dev.payspring.core.repository.PayWebhookEventLogRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class JpaWebhookIdempotencyGuardTest {

    @Mock PayWebhookEventLogRepository repository;
    JpaWebhookIdempotencyGuard guard;

    @BeforeEach
    void setUp() {
        guard = new JpaWebhookIdempotencyGuard(repository);
    }

    @Test
    void firstDeliveryIsClaimed() {
        when(repository.findByProcessorAndProcessorEventId("stripe", "evt_1")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        assertThat(guard.markReceived("stripe", "evt_1", "charge.succeeded", "{}")).isTrue();
    }

    @Test
    void alreadyProcessedDeliveryIsSkipped() {
        PayWebhookEventLog processed = new PayWebhookEventLog("stripe", "evt_1", "t", "{}");
        processed.markProcessed(java.time.Instant.now());
        when(repository.findByProcessorAndProcessorEventId("stripe", "evt_1")).thenReturn(Optional.of(processed));

        assertThat(guard.markReceived("stripe", "evt_1", "charge.succeeded", "{}")).isFalse();
    }

    @Test
    void receivedButUnfinishedDeliveryIsAllowedToRunAgain() {
        PayWebhookEventLog unfinished = new PayWebhookEventLog("stripe", "evt_1", "t", "{}");
        when(repository.findByProcessorAndProcessorEventId("stripe", "evt_1")).thenReturn(Optional.of(unfinished));

        assertThat(guard.markReceived("stripe", "evt_1", "charge.succeeded", "{}")).isTrue();
    }

    @Test
    void concurrentInsertRaceIsDetectedViaConstraintViolation() {
        when(repository.findByProcessorAndProcessorEventId("stripe", "evt_1")).thenReturn(Optional.empty());
        when(repository.save(any())).thenThrow(new DataIntegrityViolationException("uq"));
        assertThat(guard.markReceived("stripe", "evt_1", "charge.succeeded", "{}")).isFalse();
    }

    @Test
    void alreadyProcessedReflectsProcessedAt() {
        PayWebhookEventLog unprocessed = new PayWebhookEventLog("stripe", "evt_1", "t", "{}");
        when(repository.findByProcessorAndProcessorEventId("stripe", "evt_1"))
                .thenReturn(Optional.of(unprocessed));
        assertThat(guard.alreadyProcessed("stripe", "evt_1")).isFalse();

        unprocessed.markProcessed(java.time.Instant.now());
        assertThat(guard.alreadyProcessed("stripe", "evt_1")).isTrue();

        when(repository.findByProcessorAndProcessorEventId("stripe", "missing")).thenReturn(Optional.empty());
        assertThat(guard.alreadyProcessed("stripe", "missing")).isFalse();
    }

    @Test
    void markProcessedSetsTimestamp() {
        PayWebhookEventLog row = new PayWebhookEventLog("stripe", "evt_1", "t", "{}");
        when(repository.findByProcessorAndProcessorEventId("stripe", "evt_1")).thenReturn(Optional.of(row));

        guard.markProcessed("stripe", "evt_1");

        assertThat(row.isProcessed()).isTrue();
    }

    @Test
    void markProcessedForUnknownEventIsNoOp() {
        when(repository.findByProcessorAndProcessorEventId("stripe", "ghost")).thenReturn(Optional.empty());
        guard.markProcessed("stripe", "ghost");
        verify(repository).findByProcessorAndProcessorEventId("stripe", "ghost");
    }
}
