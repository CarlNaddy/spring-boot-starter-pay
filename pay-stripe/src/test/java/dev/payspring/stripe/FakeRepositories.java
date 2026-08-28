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
package dev.payspring.stripe;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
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
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Mockito-backed, in-memory stand-ins for the {@code pay-core} repositories:
 * {@code save} stores by {@code processorId} and {@code findByProcessorId} reads
 * it back, so a {@link StripeProcessor} under test behaves as if a database were
 * present without needing one.
 */
final class FakeRepositories {

    final PayCustomerRepository customers = mock(PayCustomerRepository.class);
    final PayChargeRepository charges = mock(PayChargeRepository.class);
    final PaySubscriptionRepository subscriptions = mock(PaySubscriptionRepository.class);
    final PayPaymentMethodRepository paymentMethods = mock(PayPaymentMethodRepository.class);
    final PayInvoiceRepository invoices = mock(PayInvoiceRepository.class);
    final PayPriceRepository prices = mock(PayPriceRepository.class);

    final Map<String, PayCustomer> customerStore = new HashMap<>();
    final Map<String, PayCharge> chargeStore = new HashMap<>();
    final Map<String, PaySubscription> subscriptionStore = new HashMap<>();
    final Map<String, PayPaymentMethod> paymentMethodStore = new HashMap<>();
    final Map<String, PayInvoice> invoiceStore = new HashMap<>();
    final Map<String, PayPrice> priceStore = new HashMap<>();

    FakeRepositories() {
        lenient().when(customers.save(any())).thenAnswer(i -> {
            PayCustomer c = i.getArgument(0);
            customerStore.put(c.getProcessorId(), c);
            return c;
        });
        lenient().when(customers.findByProcessorAndProcessorId(eq("stripe"), anyString()))
                .thenAnswer(i -> Optional.ofNullable(customerStore.get(i.<String>getArgument(1))));
        lenient().when(customers.findByOwnerTypeAndOwnerIdAndProcessor(anyString(), anyString(), eq("stripe")))
                .thenAnswer(i -> customerStore.values().stream()
                        .filter(c -> c.getOwnerType().equals(i.getArgument(0))
                                && c.getOwnerId().equals(i.getArgument(1)))
                        .findFirst());

        lenient().when(charges.save(any())).thenAnswer(i -> {
            PayCharge c = i.getArgument(0);
            chargeStore.put(c.getProcessorId(), c);
            return c;
        });
        lenient().when(charges.findByProcessorId(anyString()))
                .thenAnswer(i -> Optional.ofNullable(chargeStore.get(i.<String>getArgument(0))));

        lenient().when(subscriptions.save(any())).thenAnswer(i -> {
            PaySubscription s = i.getArgument(0);
            subscriptionStore.put(s.getProcessorId(), s);
            return s;
        });
        lenient().when(subscriptions.findByProcessorId(anyString()))
                .thenAnswer(i -> Optional.ofNullable(subscriptionStore.get(i.<String>getArgument(0))));

        lenient().when(paymentMethods.save(any())).thenAnswer(i -> {
            PayPaymentMethod pm = i.getArgument(0);
            paymentMethodStore.put(pm.getProcessorId(), pm);
            return pm;
        });
        lenient().when(paymentMethods.findByProcessorId(anyString()))
                .thenAnswer(i -> Optional.ofNullable(paymentMethodStore.get(i.<String>getArgument(0))));

        lenient().when(invoices.save(any())).thenAnswer(i -> {
            PayInvoice inv = i.getArgument(0);
            invoiceStore.put(inv.getProcessorId(), inv);
            return inv;
        });
        lenient().when(invoices.findByProcessorId(anyString()))
                .thenAnswer(i -> Optional.ofNullable(invoiceStore.get(i.<String>getArgument(0))));

        lenient().when(prices.save(any())).thenAnswer(i -> {
            PayPrice p = i.getArgument(0);
            priceStore.put(p.getProcessorId(), p);
            return p;
        });
        lenient().when(prices.findByProcessorAndProcessorId(eq("stripe"), anyString()))
                .thenAnswer(i -> Optional.ofNullable(priceStore.get(i.<String>getArgument(1))));

        lenient().doAnswer(i -> {
            paymentMethodStore.remove(((PayPaymentMethod) i.getArgument(0)).getProcessorId());
            return null;
        }).when(paymentMethods).delete(any());
    }

    StripeProcessor processor(com.stripe.StripeClient client, String webhookSecret) {
        return new StripeProcessor(client, webhookSecret, customers, charges, subscriptions,
                paymentMethods, invoices, prices);
    }

    StripeProcessor processor(com.stripe.StripeClient client, String webhookSecret,
            dev.payspring.core.model.CheckoutUrls checkoutUrls) {
        return new StripeProcessor(client, new StripeWebhookVerifier(webhookSecret), new StripeEventMapper(),
                new StripeErrorTranslator(), new StripeIdMapper(), syncMapper(), checkoutUrls,
                customers, subscriptions, charges);
    }

    StripeSyncMapper syncMapper() {
        return new StripeSyncMapper(customers, charges, subscriptions, paymentMethods, invoices, prices);
    }

    StripeStateSynchronizer synchronizer(com.stripe.StripeClient client) {
        return new StripeStateSynchronizer(client, syncMapper(), new StripeErrorTranslator(),
                subscriptions, charges, invoices, paymentMethods, customers);
    }
}
