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
package dev.payspring.autoconfigure;

import dev.payspring.autoconfigure.web.PayWebhookController;
import dev.payspring.autoconfigure.web.PayWebhookObserver;
import dev.payspring.core.event.PayEventDispatcher;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.PaymentProcessorRegistry;
import dev.payspring.core.sync.NoOpStateSynchronizer;
import dev.payspring.core.sync.PayStateSynchronizer;
import dev.payspring.core.webhook.WebhookIdempotencyGuard;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Mounts the {@link PayWebhookController} at {@code ${pay.webhook-path}/{processor}}
 * when a {@link PaymentProcessor} is present, this is a servlet web app, and
 * {@code pay.auto-webhook-endpoint} is not false.
 *
 * <p>Also supplies the {@link NoOpStateSynchronizer} fallback — it runs after
 * {@link PayStripeAutoConfiguration}, so a processor that ships a real
 * {@link PayStateSynchronizer} (Stripe does) wins.</p>
 */
@AutoConfiguration(after = {PayAutoConfiguration.class, PayStripeAutoConfiguration.class})
@AutoConfigureAfter(WebMvcAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "pay", name = "auto-webhook-endpoint", havingValue = "true", matchIfMissing = true)
@ConditionalOnBean(PaymentProcessor.class)
public class PayWebhookWebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(PayStateSynchronizer.class)
    public PayStateSynchronizer payStateSynchronizer() {
        return new NoOpStateSynchronizer();
    }

    @Bean
    @ConditionalOnMissingBean
    public PayWebhookController payWebhookController(PaymentProcessorRegistry registry,
            PayEventDispatcher dispatcher, WebhookIdempotencyGuard idempotencyGuard,
            PayStateSynchronizer synchronizer, ObjectProvider<PayWebhookObserver> observer) {
        return new PayWebhookController(registry, dispatcher, idempotencyGuard, synchronizer,
                observer.getIfAvailable(() -> PayWebhookObserver.NOOP));
    }
}
