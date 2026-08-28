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
package dev.payspring.demo;

import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.SubscriptionParams;
import dev.payspring.core.processor.IdempotencyKey;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.PaymentProcessorRegistry;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import java.security.Principal;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * The whole billing integration surface of the sample. It uses only
 * {@code dev.payspring.*} types — no {@code com.stripe.*} import anywhere — so
 * swapping the processor is a config change, not a code change.
 */
@Service
public class DemoBillingService {

    static final String OWNER_TYPE = "DemoUser";
    static final String SUBSCRIPTION_NAME = "default";
    static final String PRICE_STANDARD = "price_standard";
    static final String PRICE_PRO = "price_pro";

    private final PaymentProcessorRegistry processors;
    private final PayCustomerRepository customers;
    private final PaySubscriptionRepository subscriptions;

    public DemoBillingService(PaymentProcessorRegistry processors, PayCustomerRepository customers,
            PaySubscriptionRepository subscriptions) {
        this.processors = processors;
        this.customers = customers;
        this.subscriptions = subscriptions;
    }

    /** {@code findOrCreateCustomer} → {@code subscribe}. */
    public PaySubscription subscribe(Principal principal, String priceId) {
        String owner = name(principal);
        PaymentProcessor processor = processors.getDefault();
        PayCustomer customer = processor.findOrCreateCustomer(
                new CustomerParams(OWNER_TYPE, owner, owner + "@example.com", owner));
        return processor.subscribe(customer,
                new SubscriptionParams(SUBSCRIPTION_NAME, priceId),
                IdempotencyKey.of("demo-subscribe", owner, priceId));
    }

    /** {@code swapPlan} on the caller's current subscription. */
    public PaySubscription swapPlan(Principal principal, String newPriceId) {
        PaySubscription current = requireSubscription(principal);
        return processors.forCustomer(current.getCustomer()).swapPlan(current, newPriceId);
    }

    /** {@code cancelSubscription} — {@code atPeriodEnd} true keeps access until the period ends. */
    public PaySubscription cancel(Principal principal, boolean atPeriodEnd) {
        PaySubscription current = requireSubscription(principal);
        return processors.forCustomer(current.getCustomer()).cancelSubscription(current, atPeriodEnd);
    }

    public Optional<PaySubscription> currentSubscription(Principal principal) {
        if (principal == null) {
            return Optional.empty();
        }
        List<PaySubscription> owned =
                subscriptions.findByCustomer_OwnerTypeAndCustomer_OwnerId(OWNER_TYPE, principal.getName());
        return owned.stream().filter(s -> !s.canceled()).findFirst().or(() -> owned.stream().findFirst());
    }

    private PaySubscription requireSubscription(Principal principal) {
        return currentSubscription(principal)
                .orElseThrow(() -> new IllegalStateException("No subscription for " + name(principal)));
    }

    private static String name(Principal principal) {
        if (principal == null) {
            throw new IllegalStateException("Authentication required");
        }
        return principal.getName();
    }
}
