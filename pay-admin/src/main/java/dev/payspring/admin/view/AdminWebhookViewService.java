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
package dev.payspring.admin.view;

import dev.payspring.core.model.PayWebhookEventLog;
import dev.payspring.core.repository.PayWebhookEventLogRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Query-only paged webhook log with a raw-payload viewer. Filterable by event
 * {@code type} and by processed state.
 */
public class AdminWebhookViewService {

    private final PayWebhookEventLogRepository webhookLog;

    public AdminWebhookViewService(PayWebhookEventLogRepository webhookLog) {
        this.webhookLog = webhookLog;
    }

    @Transactional(readOnly = true)
    public Page<PayWebhookEventLog> list(String type, Boolean unprocessedOnly, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        boolean hasType = type != null && !type.isBlank();
        boolean pendingOnly = Boolean.TRUE.equals(unprocessedOnly);
        if (hasType && pendingOnly) {
            return webhookLog.findByTypeAndProcessedAtIsNullOrderByReceivedAtDesc(type.trim(), pageable);
        }
        if (hasType) {
            return webhookLog.findByTypeOrderByReceivedAtDesc(type.trim(), pageable);
        }
        if (pendingOnly) {
            return webhookLog.findByProcessedAtIsNullOrderByReceivedAtDesc(pageable);
        }
        return webhookLog.findAllByOrderByReceivedAtDesc(pageable);
    }

    @Transactional(readOnly = true)
    public Optional<PayWebhookEventLog> detail(UUID id) {
        return webhookLog.findById(id);
    }
}
