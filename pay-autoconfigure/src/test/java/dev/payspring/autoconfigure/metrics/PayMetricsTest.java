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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.payspring.core.event.PayChargeEvent;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.repository.PaySubscriptionRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PayMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @Test
    void webhookObserverCountsAndTimesEachDelivery() {
        PayWebhookMetricsObserver observer = new PayWebhookMetricsObserver(registry);
        PayWebhookEvent event = new PayWebhookEvent("stripe", "evt_1",
                PayWebhookEvent.Type.CHARGE_SUCCEEDED, Instant.EPOCH, Map.of());

        observer.observe("stripe", event, () -> { });

        assertThat(registry.get("pay.webhooks.received")
                .tags("type", "CHARGE_SUCCEEDED", "processor", "stripe")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("pay.webhooks.processing.duration")
                .tag("processor", "stripe").timer().count()).isEqualTo(1L);
    }

    @Test
    void recordSyncCountsTheOutcome() {
        PayWebhookMetricsObserver observer = new PayWebhookMetricsObserver(registry);
        PayWebhookEvent event = new PayWebhookEvent("stripe", "evt_3",
                PayWebhookEvent.Type.SUBSCRIPTION_CREATED, Instant.EPOCH, Map.of());

        observer.recordSync("stripe", event, "CREATED");

        assertThat(registry.get("pay.webhooks.synced")
                .tags("type", "SUBSCRIPTION_CREATED", "processor", "stripe", "outcome", "CREATED")
                .counter().count()).isEqualTo(1.0);
    }

    @Test
    void webhookObserverStillRecordsTimingWhenDispatchThrows() {
        PayWebhookMetricsObserver observer = new PayWebhookMetricsObserver(registry);
        PayWebhookEvent event = new PayWebhookEvent("stripe", "evt_2",
                PayWebhookEvent.Type.SUBSCRIPTION_UPDATED, Instant.EPOCH, Map.of());

        try {
            observer.observe("stripe", event, () -> {
                throw new IllegalStateException("boom");
            });
        } catch (IllegalStateException expected) {
            // propagated, as documented
        }

        assertThat(registry.get("pay.webhooks.processing.duration").timer().count()).isEqualTo(1L);
    }

    @Test
    void chargeCounterIsTaggedByStatusAndSubscriptionGaugeReadsTheRepository() {
        PaySubscriptionRepository subscriptions = mock(PaySubscriptionRepository.class);
        when(subscriptions.countByStatus(PaySubscription.SubscriptionStatus.ACTIVE)).thenReturn(7L);
        PayBillingMetrics metrics = new PayBillingMetrics(registry, subscriptions);

        PayCustomer customer = new PayCustomer("User", "1", "stripe", "cus_1");
        PayCharge charge = new PayCharge(customer, "pi_1", Money.of(500, "USD"),
                PayCharge.ChargeStatus.SUCCEEDED);
        metrics.onCharge(new PayChargeEvent(this, charge, PayWebhookEvent.Type.CHARGE_SUCCEEDED));

        assertThat(registry.get("pay.charges.total").tag("status", "SUCCEEDED").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.get("pay.subscriptions.active").gauge().value()).isEqualTo(7.0);
    }
}
