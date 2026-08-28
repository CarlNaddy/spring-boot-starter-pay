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
package dev.payspring.core.processor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.payspring.core.exception.NoSuchPaymentProcessorException;
import dev.payspring.core.exception.PayException;
import dev.payspring.core.model.PayCustomer;
import java.util.List;
import org.junit.jupiter.api.Test;

class DefaultPaymentProcessorRegistryTest {

    private static PaymentProcessor processor(String name) {
        PaymentProcessor processor = mock(PaymentProcessor.class);
        when(processor.name()).thenReturn(name);
        return processor;
    }

    @Test
    void singleProcessorIsTheDefaultWithNoConfig() {
        PaymentProcessor stripe = processor("stripe");

        PaymentProcessorRegistry registry = new DefaultPaymentProcessorRegistry(List.of(stripe), null);

        assertThat(registry.getDefault()).isSameAs(stripe);
    }

    @Test
    void blankDefaultNameIsTreatedAsUnset() {
        PaymentProcessor stripe = processor("stripe");

        PaymentProcessorRegistry registry = new DefaultPaymentProcessorRegistry(List.of(stripe), "   ");

        assertThat(registry.getDefault()).isSameAs(stripe);
    }

    @Test
    void ambiguousDefaultThrowsListingEveryName() {
        PaymentProcessorRegistry registry =
                new DefaultPaymentProcessorRegistry(List.of(processor("stripe"), processor("fake")), null);

        assertThatThrownBy(registry::getDefault)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("stripe")
                .hasMessageContaining("fake")
                .hasMessageContaining("pay.default-processor");
    }

    @Test
    void configuredDefaultSelectsThatProcessor() {
        PaymentProcessor stripe = processor("stripe");
        PaymentProcessor fake = processor("fake");

        PaymentProcessorRegistry registry =
                new DefaultPaymentProcessorRegistry(List.of(stripe, fake), "fake");

        assertThat(registry.getDefault()).isSameAs(fake);
    }

    @Test
    void configuredDefaultIsMatchedCaseInsensitively() {
        PaymentProcessor stripe = processor("stripe");

        PaymentProcessorRegistry registry =
                new DefaultPaymentProcessorRegistry(List.of(stripe, processor("fake")), "STRIPE");

        assertThat(registry.getDefault()).isSameAs(stripe);
    }

    @Test
    void configuredDefaultNamingNoProcessorThrows() {
        PaymentProcessorRegistry registry =
                new DefaultPaymentProcessorRegistry(List.of(processor("stripe"), processor("fake")), "paddle");

        assertThatThrownBy(registry::getDefault)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("paddle")
                .hasMessageContaining("stripe");
    }

    @Test
    void duplicateNamesRejectConstruction() {
        assertThatThrownBy(() ->
                new DefaultPaymentProcessorRegistry(List.of(processor("stripe"), processor("Stripe")), null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Stripe");
    }

    @Test
    void emptyProcessorSetRejectsConstruction() {
        assertThatThrownBy(() -> new DefaultPaymentProcessorRegistry(List.of(), "stripe"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No PaymentProcessor");
    }

    @Test
    void lookupIsCaseInsensitive() {
        PaymentProcessor stripe = processor("stripe");

        PaymentProcessorRegistry registry = new DefaultPaymentProcessorRegistry(List.of(stripe), null);

        assertThat(registry.find("STRIPE")).containsSame(stripe);
        assertThat(registry.find("  Stripe  ")).containsSame(stripe);
        assertThat(registry.get("Stripe")).isSameAs(stripe);
    }

    @Test
    void findReturnsEmptyForUnknownOrBlankName() {
        PaymentProcessorRegistry registry =
                new DefaultPaymentProcessorRegistry(List.of(processor("stripe")), null);

        assertThat(registry.find("nope")).isEmpty();
        assertThat(registry.find(null)).isEmpty();
        assertThat(registry.find("")).isEmpty();
    }

    @Test
    void getThrowsNoSuchProcessorForUnknownName() {
        PaymentProcessorRegistry registry =
                new DefaultPaymentProcessorRegistry(List.of(processor("stripe")), null);

        assertThatExceptionOfType(NoSuchPaymentProcessorException.class)
                .isThrownBy(() -> registry.get("nope"))
                .withMessageContaining("nope")
                .withMessageContaining("stripe");
        assertThat(new NoSuchPaymentProcessorException("x")).isInstanceOf(PayException.class);
    }

    @Test
    void allIsAnUnmodifiableViewInRegistrationOrder() {
        PaymentProcessor stripe = processor("stripe");
        PaymentProcessor fake = processor("fake");

        PaymentProcessorRegistry registry = new DefaultPaymentProcessorRegistry(List.of(stripe, fake), "stripe");

        assertThat(registry.all()).containsExactly(stripe, fake);
        assertThatThrownBy(() -> registry.all().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void forCustomerFollowsTheCustomersStoredProcessor() {
        PaymentProcessor stripe = processor("stripe");
        PaymentProcessor fake = processor("fake");
        PaymentProcessorRegistry registry =
                new DefaultPaymentProcessorRegistry(List.of(stripe, fake), "stripe");
        PayCustomer customer = new PayCustomer("User", "1", "fake", "cus_1");

        assertThat(registry.forCustomer(customer)).isSameAs(fake);
    }

    @Test
    void forCustomerThrowsWhenTheStoredProcessorIsGone() {
        PaymentProcessorRegistry registry =
                new DefaultPaymentProcessorRegistry(List.of(processor("stripe")), null);
        PayCustomer customer = new PayCustomer("User", "1", "braintree", "cus_1");

        assertThatExceptionOfType(NoSuchPaymentProcessorException.class)
                .isThrownBy(() -> registry.forCustomer(customer));
    }
}
