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

import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCharge.ChargeStatus;
import dev.payspring.core.repository.PayChargeRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

/** Query-only paged list + detail views over {@link PayCharge}. */
public class AdminChargeViewService {

    private final PayChargeRepository charges;

    public AdminChargeViewService(PayChargeRepository charges) {
        this.charges = charges;
    }

    @Transactional(readOnly = true)
    public Page<PayCharge> list(String status, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        ChargeStatus parsed = parseStatus(status);
        if (parsed != null) {
            return charges.findByStatus(parsed, pageable);
        }
        return charges.findAllByOrderByCreatedAtDesc(pageable);
    }

    @Transactional(readOnly = true)
    public Optional<PayCharge> detail(UUID id) {
        return charges.findById(id);
    }

    private static ChargeStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ChargeStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
