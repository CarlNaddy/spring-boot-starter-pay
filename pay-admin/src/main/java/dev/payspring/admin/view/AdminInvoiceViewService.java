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

import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.repository.PayInvoiceRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/** Query-only paged list + detail views over {@link PayInvoice}. */
public class AdminInvoiceViewService {

    private final PayInvoiceRepository invoices;

    public AdminInvoiceViewService(PayInvoiceRepository invoices) {
        this.invoices = invoices;
    }

    @Transactional(readOnly = true)
    public Page<PayInvoice> list(String status, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<PayInvoice> all = invoices.findAll(pageable);
        if (status == null || status.isBlank()) {
            return all;
        }
        // PayInvoice.status is a free-form provider string, so filter in memory on
        // the requested page rather than adding a derived query for an open set.
        String wanted = status.trim();
        java.util.List<PayInvoice> filtered = all.getContent().stream()
                .filter(i -> wanted.equalsIgnoreCase(i.getStatus()))
                .toList();
        return new org.springframework.data.domain.PageImpl<>(filtered, pageable, filtered.size());
    }

    @Transactional(readOnly = true)
    public Optional<PayInvoice> detail(UUID id) {
        return invoices.findById(id);
    }
}
