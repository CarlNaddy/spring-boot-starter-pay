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

import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * Query-only views over {@link PayCustomer}: a filterable paged list and a detail
 * that aggregates the customer's charges, subscriptions, payment methods, and
 * invoices. Every query is a Spring Data derived query — no native SQL.
 */
public class AdminCustomerViewService {

    private final PayCustomerRepository customers;
    private final PaySubscriptionRepository subscriptions;
    private final PayChargeRepository charges;
    private final PayPaymentMethodRepository paymentMethods;
    private final PayInvoiceRepository invoices;

    public AdminCustomerViewService(PayCustomerRepository customers, PaySubscriptionRepository subscriptions,
            PayChargeRepository charges, PayPaymentMethodRepository paymentMethods,
            PayInvoiceRepository invoices) {
        this.customers = customers;
        this.subscriptions = subscriptions;
        this.charges = charges;
        this.paymentMethods = paymentMethods;
        this.invoices = invoices;
    }

    @Transactional(readOnly = true)
    public Page<PayCustomer> list(String email, String processor, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        if (email != null && !email.isBlank()) {
            return customers.findByEmailContainingIgnoreCase(email.trim(), pageable);
        }
        if (processor != null && !processor.isBlank()) {
            return customers.findByProcessor(processor.trim(), pageable);
        }
        return customers.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public Optional<CustomerDetailView> detail(UUID id) {
        return customers.findById(id).map(customer -> new CustomerDetailView(
                customer,
                subscriptions.findByCustomer_IdOrderByCreatedAtDesc(id),
                charges.findByCustomer_IdOrderByCreatedAtDesc(id),
                paymentMethods.findByCustomer_Id(id),
                invoices.findByCustomer_IdOrderByCreatedAtDesc(id)));
    }
}
