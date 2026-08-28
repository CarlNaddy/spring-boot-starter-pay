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

import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.fake.FakePaymentProcessor;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.ClassUtils;

/**
 * Registers the {@link FakePaymentProcessor} — the offline, in-memory processor —
 * when either {@code pay.default-processor=fake} is set <em>or</em> the Stripe
 * SDK is absent from the classpath (so an app that pulls only {@code pay-starter}
 * without {@code pay-stripe} still gets a working processor for local dev and
 * tests). It joins the {@code PaymentProcessorRegistry} like any other processor;
 * its webhooks fall through to the {@code NoOpStateSynchronizer}.
 *
 * <p>Spring has no built-in "OR" across {@code @ConditionalOnMissingClass} and
 * {@code @ConditionalOnProperty}, so {@link OnFakeSelected} expresses it.</p>
 */
@AutoConfiguration(after = PayStripeAutoConfiguration.class)
@Conditional(PayFakeProcessorAutoConfiguration.OnFakeSelected.class)
public class PayFakeProcessorAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "fakePaymentProcessor")
    public PaymentProcessor fakePaymentProcessor(PayCustomerRepository customers, PayChargeRepository charges,
            PaySubscriptionRepository subscriptions, PayPaymentMethodRepository paymentMethods,
            PayInvoiceRepository invoices, PayPriceRepository prices) {
        return new FakePaymentProcessor(customers, charges, subscriptions, paymentMethods, invoices, prices);
    }

    /** {@code pay.default-processor=fake}, or the Stripe SDK is not on the classpath. */
    static final class OnFakeSelected implements Condition {

        private static final String STRIPE_MARKER = "com.stripe.model.Event";

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            boolean stripeAbsent = !ClassUtils.isPresent(STRIPE_MARKER, context.getClassLoader());
            boolean fakeRequested = "fake".equalsIgnoreCase(
                    context.getEnvironment().getProperty("pay.default-processor"));
            return stripeAbsent || fakeRequested;
        }
    }
}
