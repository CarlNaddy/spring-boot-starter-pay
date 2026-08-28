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
package dev.payspring.core.repository;

import dev.payspring.core.model.PayCharge;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link PayCharge}. */
public interface PayChargeRepository extends JpaRepository<PayCharge, UUID> {

    Optional<PayCharge> findByProcessorId(String processorId);

    List<PayCharge> findByCustomer_OwnerTypeAndCustomer_OwnerId(String ownerType, String ownerId);

    List<PayCharge> findByStatusAndCreatedAtAfter(PayCharge.ChargeStatus status, Instant after);

    /** Every charge created since {@code after}; backs the admin dashboard's 30-day totals. */
    List<PayCharge> findByCreatedAtAfter(Instant after);

    /** Charges for one customer, newest first; backs the admin customer-detail view. */
    List<PayCharge> findByCustomer_IdOrderByCreatedAtDesc(UUID customerId);

    /** Paged charges filtered by status; backs the admin charge list. */
    Page<PayCharge> findByStatus(PayCharge.ChargeStatus status, Pageable pageable);

    Page<PayCharge> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
