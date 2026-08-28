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

import dev.payspring.core.event.PayEventDispatcher;
import dev.payspring.core.processor.DefaultPaymentProcessorRegistry;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.PaymentProcessorRegistry;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import dev.payspring.core.repository.PayWebhookEventLogRepository;
import dev.payspring.core.webhook.JpaWebhookIdempotencyGuard;
import dev.payspring.core.webhook.WebhookIdempotencyGuard;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.SimpleApplicationEventMulticaster;
import org.springframework.context.support.AbstractApplicationContext;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Root autoconfiguration for the payments module. Component scanning never
 * reaches {@code dev.payspring.core} (it is outside the host's base package), so
 * every {@code pay-core} bean is declared explicitly here.
 *
 * <p>All beans are {@code @ConditionalOnMissingBean} — a host application that
 * declares its own {@link PayEventDispatcher}, {@link WebhookIdempotencyGuard}, or
 * {@link PaymentProcessorRegistry} wins. A host {@link PaymentProcessor} bean is
 * additive: it joins the registry alongside the built-in ones.</p>
 */
@AutoConfiguration
@EnableConfigurationProperties(PayProperties.class)
@EntityScan("dev.payspring.core.model")
@EnableJpaRepositories("dev.payspring.core.repository")
public class PayAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(PayAutoConfiguration.class);

    @Bean
    @ConditionalOnMissingBean
    public PayEventDispatcher payEventDispatcher(PayChargeRepository charges,
            PaySubscriptionRepository subscriptions, PayInvoiceRepository invoices,
            PayPaymentMethodRepository paymentMethods, ApplicationEventPublisher publisher) {
        return new PayEventDispatcher(charges, subscriptions, invoices, paymentMethods, publisher);
    }

    @Bean
    @ConditionalOnMissingBean
    public WebhookIdempotencyGuard webhookIdempotencyGuard(PayWebhookEventLogRepository repository) {
        return new JpaWebhookIdempotencyGuard(repository);
    }

    @Bean
    @ConditionalOnMissingBean
    public PaymentProcessorRegistry paymentProcessorRegistry(List<PaymentProcessor> processors,
            PayProperties properties) {
        return new DefaultPaymentProcessorRegistry(processors, properties.getDefaultProcessor());
    }

    /**
     * Replace the default application event multicaster with one that catches
     * {@code @EventListener} exceptions instead of letting them propagate — the
     * webhook controller relies on this so a broken domain listener does not turn
     * into a {@code 500} and an infinite provider-retry loop. Events are still
     * published synchronously ({@link SyncTaskExecutor}). A host app that declares
     * its own {@code applicationEventMulticaster} bean keeps full control.
     */
    @Bean(name = AbstractApplicationContext.APPLICATION_EVENT_MULTICASTER_BEAN_NAME)
    @ConditionalOnMissingBean(name = AbstractApplicationContext.APPLICATION_EVENT_MULTICASTER_BEAN_NAME)
    public SimpleApplicationEventMulticaster applicationEventMulticaster() {
        SimpleApplicationEventMulticaster multicaster = new SimpleApplicationEventMulticaster();
        multicaster.setTaskExecutor(new SyncTaskExecutor());
        multicaster.setErrorHandler(throwable ->
                log.error("A @EventListener threw while handling a Pay event; "
                        + "the webhook is still acknowledged so the provider stops retrying", throwable));
        return multicaster;
    }
}
