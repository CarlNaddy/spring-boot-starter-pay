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
import dev.payspring.core.model.CheckoutUrls;
import dev.payspring.core.repository.PaySubscriptionRepository;
import dev.payspring.core.sync.PayStateSynchronizer;
import dev.payspring.stripe.StripeClientFactory;
import dev.payspring.stripe.StripeErrorTranslator;
import dev.payspring.stripe.StripeEventMapper;
import dev.payspring.stripe.StripeIdMapper;
import dev.payspring.stripe.StripeProcessor;
import dev.payspring.stripe.StripeStateSynchronizer;
import dev.payspring.stripe.StripeSyncMapper;
import dev.payspring.stripe.StripeWebhookVerifier;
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
 * supply a pre-built client. The single {@link StripeSyncMapper} bean is shared
 * by the {@link StripeProcessor} (mutating SPI) and the
 * {@link StripeStateSynchronizer} (webhook sync) — one Stripe-object → entity
 * mapping. The {@code StripeProcessor} bean is {@code @ConditionalOnMissingBean}
 * by name so several processors may coexist in the registry.</p>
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
    @ConditionalOnMissingBean
    public StripeSyncMapper stripeSyncMapper(PayCustomerRepository customers, PayChargeRepository charges,
            PaySubscriptionRepository subscriptions, PayPaymentMethodRepository paymentMethods,
            PayInvoiceRepository invoices, PayPriceRepository prices) {
        return new StripeSyncMapper(customers, charges, subscriptions, paymentMethods, invoices, prices);
    }

    @Bean
    @ConditionalOnMissingBean
    public StripeErrorTranslator stripeErrorTranslator() {
        return new StripeErrorTranslator();
    }

    @Bean
    @ConditionalOnMissingBean
    public StripeIdMapper stripeIdMapper() {
        return new StripeIdMapper();
    }

    @Bean
    @ConditionalOnMissingBean
    public StripeEventMapper stripeEventMapper() {
        return new StripeEventMapper();
    }

    @Bean
    @ConditionalOnMissingBean
    public StripeWebhookVerifier stripeWebhookVerifier(PayProperties properties) {
        return new StripeWebhookVerifier(properties.getStripe().getWebhookSecret());
    }

    @Bean
    @ConditionalOnMissingBean
    public CheckoutUrls payCheckoutUrls(PayProperties properties) {
        PayProperties.Checkout checkout = properties.getCheckout();
        return new CheckoutUrls(checkout.getDefaultSuccessUrl(), checkout.getDefaultCancelUrl(),
                checkout.getDefaultPortalReturnUrl());
    }

    @Bean
    @ConditionalOnMissingBean(name = "stripePaymentProcessor")
    public PaymentProcessor stripePaymentProcessor(StripeClient client, StripeWebhookVerifier verifier,
            StripeEventMapper eventMapper, StripeErrorTranslator errorTranslator, StripeIdMapper idMapper,
            StripeSyncMapper syncMapper, CheckoutUrls checkoutUrls, PayCustomerRepository customers,
            PaySubscriptionRepository subscriptions, PayChargeRepository charges) {
        return new StripeProcessor(client, verifier, eventMapper, errorTranslator, idMapper, syncMapper,
                checkoutUrls, customers, subscriptions, charges);
    }

    @Bean
    @ConditionalOnMissingBean(PayStateSynchronizer.class)
    public StripeStateSynchronizer stripeStateSynchronizer(StripeClient client, StripeSyncMapper syncMapper,
            StripeErrorTranslator errorTranslator, PaySubscriptionRepository subscriptions,
            PayChargeRepository charges, PayInvoiceRepository invoices,
            PayPaymentMethodRepository paymentMethods, PayCustomerRepository customers) {
        return new StripeStateSynchronizer(client, syncMapper, errorTranslator, subscriptions, charges,
                invoices, paymentMethods, customers);
    }
}
