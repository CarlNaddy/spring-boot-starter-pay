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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.fake.FakePaymentProcessor;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import com.stripe.model.Event;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class PayFakeProcessorAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PayFakeProcessorAutoConfiguration.class))
            .withBean(PayCustomerRepository.class, () -> mock(PayCustomerRepository.class))
            .withBean(PayChargeRepository.class, () -> mock(PayChargeRepository.class))
            .withBean(PaySubscriptionRepository.class, () -> mock(PaySubscriptionRepository.class))
            .withBean(PayPaymentMethodRepository.class, () -> mock(PayPaymentMethodRepository.class))
            .withBean(PayInvoiceRepository.class, () -> mock(PayInvoiceRepository.class))
            .withBean(PayPriceRepository.class, () -> mock(PayPriceRepository.class));

    @Test
    void fakeProcessorIsRegisteredWhenRequestedByProperty() {
        runner.withPropertyValues("pay.default-processor=fake").run(context -> {
            assertThat(context).hasSingleBean(PaymentProcessor.class);
            assertThat(context.getBean(PaymentProcessor.class)).isInstanceOf(FakePaymentProcessor.class);
        });
    }

    @Test
    void notRegisteredWhenStripeIsOnTheClasspathAndNotRequested() {
        // com.stripe.model.Event is on the test classpath (pay-stripe is a test dep)
        // and pay.default-processor is unset, so the fake auto-config backs off.
        runner.run(context -> assertThat(context).doesNotHaveBean("fakePaymentProcessor"));
    }

    @Test
    void fakeProcessorIsTheSoleProcessorWhenTheStripeSdkIsAbsent() {
        // Hide com.stripe.model.Event so the @Conditional's classpath check fires,
        // matching an app that pulls pay-starter without pay-stripe.
        runner.withClassLoader(new FilteredClassLoader(Event.class)).run(context -> {
            assertThat(context).hasSingleBean(PaymentProcessor.class);
            assertThat(context.getBean(PaymentProcessor.class)).isInstanceOf(FakePaymentProcessor.class);
        });
    }

    @Test
    void appProvidedFakeProcessorBeanWins() {
        PaymentProcessor custom = mock(FakePaymentProcessor.class);
        runner.withPropertyValues("pay.default-processor=fake")
                .withBean("fakePaymentProcessor", PaymentProcessor.class, () -> custom)
                .run(context -> {
                    assertThat(context.getBean("fakePaymentProcessor")).isSameAs(custom);
                    assertThat(context.getBeanProvider(PaymentProcessor.class).stream().toList())
                            .containsExactly(custom);
                });
    }
}
