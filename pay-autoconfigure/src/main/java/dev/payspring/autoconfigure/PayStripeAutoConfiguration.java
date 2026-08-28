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

import com.stripe.StripeClient;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import dev.payspring.stripe.StripeClientFactory;
import dev.payspring.stripe.StripeProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * Wires the Stripe adapter when {@code stripe-java} is on the classpath (i.e. the
 * app depends on {@code pay-stripe}) and {@code pay.stripe.enabled} is not false.
 *
 * <p>The {@link StripeClient} is {@code @ConditionalOnMissingBean}, so an app can
 * supply a pre-built client (custom HTTP client, Connect account, …). The
 * {@link StripeProcessor} bean is {@code @ConditionalOnMissingBean(name=…)} rather
 * than by type: several processors may coexist, each joining the
 * {@code PaymentProcessorRegistry}.</p>
 */
@AutoConfiguration(after = PayAutoConfiguration.class)
@ConditionalOnClass(StripeClient.class)
@ConditionalOnProperty(prefix = "pay.stripe", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PayStripeAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(StripeClient.class)
    public StripeClient stripeClient(PayProperties properties) {
        PayProperties.Stripe stripe = properties.getStripe();
        return StripeClientFactory.create(
                stripe.getApiKey(),
                (int) stripe.getConnectTimeout().toMillis(),
                (int) stripe.getReadTimeout().toMillis());
    }

    @Bean
    @ConditionalOnMissingBean(name = "stripePaymentProcessor")
    public PaymentProcessor stripePaymentProcessor(StripeClient stripeClient, PayProperties properties,
            PayCustomerRepository customers, PayChargeRepository charges,
            PaySubscriptionRepository subscriptions, PayPaymentMethodRepository paymentMethods,
            PayInvoiceRepository invoices, PayPriceRepository prices) {
        return new StripeProcessor(stripeClient, properties.getStripe().getWebhookSecret(),
                customers, charges, subscriptions, paymentMethods, invoices, prices);
    }
}
