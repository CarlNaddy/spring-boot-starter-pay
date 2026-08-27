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

import dev.payspring.auth.model.PayUser;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.processor.PaymentProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Bridges the two starters: if both {@code pay-auth} and {@code pay} (payments)
 * are on the classpath and a {@link PaymentProcessor} bean exists, automatically
 * create a {@code PayCustomer} whenever a new {@link PayUser} registers. Purely
 * additive — remove this class's jar and nothing else breaks.
 */
@AutoConfiguration
@ConditionalOnClass(PaymentProcessor.class)
@ConditionalOnBean(PaymentProcessor.class)
public class PayCustomerBridgeAutoConfiguration {

    @Bean
    public PayUserRegisteredListener payUserRegisteredListener(PaymentProcessor processor) {
        return new PayUserRegisteredListener(processor);
    }

    /**
     * Listens for {@link dev.payspring.auth.event.PayUserRegisteredEvent}
     * (published by PayRegistrationService — see pay-auth) after the
     * registration transaction commits, and provisions a processor customer.
     */
    public static class PayUserRegisteredListener {

        private final PaymentProcessor processor;

        public PayUserRegisteredListener(PaymentProcessor processor) {
            this.processor = processor;
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onUserRegistered(dev.payspring.auth.event.PayUserRegisteredEvent event) {
            processor.findOrCreateCustomer(new CustomerParams(
                    "PayUser", event.userId().toString(), event.email(), null));
        }
    }
}
