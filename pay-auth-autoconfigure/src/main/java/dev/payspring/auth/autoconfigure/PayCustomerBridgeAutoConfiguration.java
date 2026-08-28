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
package dev.payspring.auth.autoconfigure;

import dev.payspring.auth.event.PayUserRegisteredEvent;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.PaymentProcessorRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * The optional {@code PayUser → PayCustomer} bridge: when a payments processor is
 * on the classpath, a newly registered user gets a {@code PayCustomer}
 * ({@code ownerType = "PayUser"}) created <em>after</em> the registration
 * transaction commits.
 *
 * <p>{@code findOrCreateCustomer} is itself idempotent on
 * {@code (ownerType, ownerId, processor)}, so a redelivered event never
 * double-creates. A processor failure is logged and swallowed — a Stripe outage
 * must not fail user registration. With the payments jars absent this
 * autoconfiguration backs off and auth is unaffected.</p>
 */
@AutoConfiguration(after = PayAuthAutoConfiguration.class)
@ConditionalOnClass(PaymentProcessor.class)
@ConditionalOnBean(PaymentProcessor.class)
public class PayCustomerBridgeAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public PayUserCustomerBridge payUserCustomerBridge(
            org.springframework.beans.factory.ObjectProvider<PaymentProcessorRegistry> registry,
            org.springframework.beans.factory.ObjectProvider<PaymentProcessor> processor) {
        return new PayUserCustomerBridge(registry, processor);
    }

    /** Listens for {@link PayUserRegisteredEvent} after commit and provisions the customer. */
    public static class PayUserCustomerBridge {

        private static final Logger log = LoggerFactory.getLogger(PayUserCustomerBridge.class);

        private final org.springframework.beans.factory.ObjectProvider<PaymentProcessorRegistry> registry;
        private final org.springframework.beans.factory.ObjectProvider<PaymentProcessor> processor;

        public PayUserCustomerBridge(
                org.springframework.beans.factory.ObjectProvider<PaymentProcessorRegistry> registry,
                org.springframework.beans.factory.ObjectProvider<PaymentProcessor> processor) {
            this.registry = registry;
            this.processor = processor;
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
        @Transactional(propagation = Propagation.REQUIRES_NEW)
        public void onUserRegistered(PayUserRegisteredEvent event) {
            PaymentProcessor target = resolveProcessor();
            if (target == null) {
                return;
            }
            try {
                target.findOrCreateCustomer(new CustomerParams(
                        "PayUser", event.userId().toString(), event.email(), null));
                log.debug("Bridged PayUser {} to a {} customer", event.userId(), target.name());
            } catch (RuntimeException e) {
                log.error("Failed to create a PayCustomer for PayUser {} — registration still succeeded",
                        event.userId(), e);
            }
        }

        private PaymentProcessor resolveProcessor() {
            PaymentProcessorRegistry reg = registry.getIfAvailable();
            if (reg != null) {
                try {
                    return reg.getDefault();
                } catch (RuntimeException e) {
                    log.debug("No default PaymentProcessor for the customer bridge: {}", e.getMessage());
                    return null;
                }
            }
            return processor.getIfAvailable();
        }
    }
}
