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
package dev.payspring.autoconfigure.metrics;

import dev.payspring.core.event.PayChargeEvent;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.repository.PaySubscriptionRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.event.EventListener;

/**
 * Binds the billing gauges/counters that are not tied to a single webhook call:
 * {@code pay.charges.total} (tag {@code status}, driven by {@link PayChargeEvent})
 * and {@code pay.subscriptions.active} (a gauge over
 * {@code PaySubscriptionRepository.countByStatus(ACTIVE)}).
 *
 * <p>All instrumentation lives in the autoconfigure module — {@code pay-core} and
 * {@code pay-stripe} carry no Micrometer dependency.</p>
 */
public class PayBillingMetrics {

    private final MeterRegistry registry;

    public PayBillingMetrics(MeterRegistry registry, PaySubscriptionRepository subscriptions) {
        this.registry = registry;
        Gauge.builder("pay.subscriptions.active",
                        () -> subscriptions.countByStatus(PaySubscription.SubscriptionStatus.ACTIVE))
                .description("Subscriptions currently in ACTIVE status")
                .register(registry);
    }

    @EventListener
    public void onCharge(PayChargeEvent event) {
        registry.counter("pay.charges.total", "status", event.charge().getStatus().name()).increment();
    }
}
