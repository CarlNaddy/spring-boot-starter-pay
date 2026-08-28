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

import dev.payspring.autoconfigure.PayAutoConfiguration;
import dev.payspring.autoconfigure.web.PayWebhookObserver;
import dev.payspring.core.repository.PaySubscriptionRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * Registers the billing metrics when Micrometer is on the classpath and
 * {@code pay.metrics.enabled} is not {@code false}:
 * {@code pay.webhooks.received{type,processor}},
 * {@code pay.webhooks.processing.duration}, {@code pay.charges.total{status}}, and
 * {@code pay.subscriptions.active}.
 */
@AutoConfiguration(after = PayAutoConfiguration.class)
@ConditionalOnClass(MeterRegistry.class)
@ConditionalOnBean(MeterRegistry.class)
@ConditionalOnProperty(prefix = "pay.metrics", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PayMetricsAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(PayWebhookObserver.class)
    public PayWebhookObserver payWebhookMetricsObserver(MeterRegistry registry) {
        return new PayWebhookMetricsObserver(registry);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayBillingMetrics payBillingMetrics(MeterRegistry registry, PaySubscriptionRepository subscriptions) {
        return new PayBillingMetrics(registry, subscriptions);
    }
}
