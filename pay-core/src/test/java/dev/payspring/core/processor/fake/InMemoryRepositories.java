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
package dev.payspring.core.processor.fake;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.model.PayPaymentMethod;
import dev.payspring.core.model.PayPrice;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Mockito-backed, in-memory stand-ins for the {@code pay-core} repositories used
 * by {@link FakePaymentProcessorTest}: {@code save} assigns a UUID (mirroring
 * {@code @UuidGenerator}) and stores the entity; the finders the fake processor
 * calls read it back.
 */
final class InMemoryRepositories {

    final PayCustomerRepository customers = mock(PayCustomerRepository.class);
    final PayChargeRepository charges = mock(PayChargeRepository.class);
    final PaySubscriptionRepository subscriptions = mock(PaySubscriptionRepository.class);
    final PayPaymentMethodRepository paymentMethods = mock(PayPaymentMethodRepository.class);
    final PayInvoiceRepository invoices = mock(PayInvoiceRepository.class);
    final PayPriceRepository prices = mock(PayPriceRepository.class);

    final List<PayCustomer> customerRows = new ArrayList<>();
    final List<PayCharge> chargeRows = new ArrayList<>();
    final List<PaySubscription> subscriptionRows = new ArrayList<>();
    final List<PayPaymentMethod> paymentMethodRows = new ArrayList<>();
    final List<PayInvoice> invoiceRows = new ArrayList<>();
    final List<PayPrice> priceRows = new ArrayList<>();

    InMemoryRepositories() {
        lenient().when(customers.save(any())).thenAnswer(i -> store(i.getArgument(0), customerRows));
        lenient().when(customers.findAll()).thenAnswer(i -> new ArrayList<>(customerRows));
        lenient().when(customers.findByOwnerTypeAndOwnerIdAndProcessor(anyString(), anyString(), anyString()))
                .thenAnswer(i -> customerRows.stream()
                        .filter(c -> c.getOwnerType().equals(i.getArgument(0))
                                && c.getOwnerId().equals(i.getArgument(1))
                                && c.getProcessor().equals(i.getArgument(2)))
                        .findFirst());

        lenient().when(charges.save(any())).thenAnswer(i -> store(i.getArgument(0), chargeRows));
        lenient().when(charges.findByProcessorId(anyString())).thenAnswer(i -> chargeRows.stream()
                .filter(c -> c.getProcessorId().equals(i.getArgument(0))).findFirst());

        lenient().when(subscriptions.save(any())).thenAnswer(i -> store(i.getArgument(0), subscriptionRows));
        lenient().when(subscriptions.findByProcessorId(anyString())).thenAnswer(i -> subscriptionRows.stream()
                .filter(s -> s.getProcessorId().equals(i.getArgument(0))).findFirst());

        lenient().when(paymentMethods.save(any())).thenAnswer(i -> store(i.getArgument(0), paymentMethodRows));
        lenient().when(paymentMethods.findByProcessorId(anyString())).thenAnswer(i -> paymentMethodRows.stream()
                .filter(pm -> pm.getProcessorId().equals(i.getArgument(0))).findFirst());

        lenient().when(invoices.save(any())).thenAnswer(i -> store(i.getArgument(0), invoiceRows));
        lenient().when(invoices.findByCustomer_IdOrderByCreatedAtDesc(any()))
                .thenAnswer(i -> invoiceRows.stream()
                        .filter(inv -> inv.getCustomer() != null
                                && i.getArgument(0).equals(inv.getCustomer().getId()))
                        .toList());

        lenient().when(prices.save(any())).thenAnswer(i -> store(i.getArgument(0), priceRows));
        lenient().when(prices.findByProcessorAndProcessorId(eq("fake"), anyString()))
                .thenAnswer(i -> priceRows.stream()
                        .filter(p -> p.getProcessorId().equals(i.getArgument(1))).findFirst());
    }

    FakePaymentProcessor processor() {
        return new FakePaymentProcessor(customers, charges, subscriptions, paymentMethods, invoices, prices);
    }

    FakePaymentProcessor processor(FakeIds ids) {
        return new FakePaymentProcessor(customers, charges, subscriptions, paymentMethods, invoices, prices, ids);
    }

    private static <T> T store(T entity, List<T> rows) {
        assignId(entity);
        rows.removeIf(existing -> idOf(existing) != null && idOf(existing).equals(idOf(entity)));
        rows.add(entity);
        return entity;
    }

    private static void assignId(Object entity) {
        try {
            var field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true);
            if (field.get(entity) == null) {
                field.set(entity, UUID.randomUUID());
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static UUID idOf(Object entity) {
        try {
            var field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true);
            return (UUID) field.get(entity);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
