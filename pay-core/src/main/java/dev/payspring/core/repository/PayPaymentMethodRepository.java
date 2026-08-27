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

import dev.payspring.core.model.PayPaymentMethod;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data repository for {@link PayPaymentMethod}. */
public interface PayPaymentMethodRepository extends JpaRepository<PayPaymentMethod, UUID> {

    Optional<PayPaymentMethod> findByProcessorId(String processorId);

    List<PayPaymentMethod> findByCustomer_Id(UUID customerId);

    @Query("select pm from PayPaymentMethod pm where pm.customer.id = :customerId and pm.isDefault = true")
    Optional<PayPaymentMethod> findDefaultForCustomer(@Param("customerId") UUID customerId);
}
