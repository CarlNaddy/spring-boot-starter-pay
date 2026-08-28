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

import dev.payspring.core.model.PayCustomer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link PayCustomer}. */
public interface PayCustomerRepository extends JpaRepository<PayCustomer, UUID> {

    Optional<PayCustomer> findByProcessorAndProcessorId(String processor, String processorId);

    Optional<PayCustomer> findByOwnerTypeAndOwnerIdAndProcessor(String ownerType, String ownerId, String processor);

    List<PayCustomer> findByOwnerTypeAndOwnerId(String ownerType, String ownerId);

    /** Paged customers whose email contains {@code email} (case-insensitive); backs the admin customer list. */
    Page<PayCustomer> findByEmailContainingIgnoreCase(String email, Pageable pageable);

    /** Paged customers on one processor; backs the admin customer list. */
    Page<PayCustomer> findByProcessor(String processor, Pageable pageable);

    Page<PayCustomer> findByOwnerType(String ownerType, Pageable pageable);
}
