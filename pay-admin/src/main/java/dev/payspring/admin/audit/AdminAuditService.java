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

import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes {@link PayAdminAuditLog} rows and reads them back for the {@code /audit}
 * view. Every mutating call in {@link dev.payspring.admin.action.AdminActionService}
 * ends with a {@link #record(String, String, String, String, Map)}.
 */
public class AdminAuditService {

    private final PayAdminAuditLogRepository repository;

    public AdminAuditService(PayAdminAuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public PayAdminAuditLog record(String actor, String action, String targetType, String targetId,
            Map<String, String> details) {
        return repository.save(new PayAdminAuditLog(actor, action, targetType, targetId, details));
    }

    @Transactional(readOnly = true)
    public Page<PayAdminAuditLog> list(int page, int size) {
        return repository.findAllByOrderByAtDesc(PageRequest.of(page, size));
    }

    @Transactional(readOnly = true)
    public Page<PayAdminAuditLog> forTarget(String targetType, String targetId, Pageable pageable) {
        return repository.findByTargetTypeAndTargetIdOrderByAtDesc(targetType, targetId, pageable);
    }
}
