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
package dev.payspring.stripe;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import dev.payspring.core.exception.PayProcessorException;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.PaySubscription.SubscriptionStatus;
import dev.payspring.core.model.SubscriptionParams;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StripeProcessorEdgeCasesTest extends AbstractStripeWireMockTest {

    private PayCustomer customer;

    @BeforeEach
    void createCustomer() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/customers")).willReturn(okJson(fixture("customer_create.json"))));
        customer = processor.createCustomer(new CustomerParams("User", "42", "ada@example.com", "Ada"));
    }

    @Test
    void changeQuantityUpdatesTheSubscriptionItem() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/subscriptions"))
                .willReturn(okJson(fixture("subscription_trialing.json"))));
        PaySubscription sub = processor.subscribe(customer,
                new SubscriptionParams("default", "price_basic", 14, null, null));

        wireMock.stubFor(get(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_trialing.json"))));
        wireMock.stubFor(post(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_active_pro.json"))));

        PaySubscription updated = processor.changeQuantity(sub, 5);

        assertThat(updated.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    void resumeRejectsAnAlreadyEndedSubscription() {
        PaySubscription ended = new PaySubscription(customer, "sub_dead", "price_x", "default",
                SubscriptionStatus.CANCELED);

        assertThatExceptionOfType(PayProcessorException.class)
                .isThrownBy(() -> processor.resume(ended))
                .satisfies(e -> assertThat(e.getRawCode()).isEqualTo("subscription_ended"));
    }

    @Test
    void retrievePaymentMethodWithoutACustomerFails() {
        wireMock.stubFor(get(urlPathEqualTo("/v1/payment_methods/pm_orphan"))
                .willReturn(okJson(fixture("payment_method_unattached.json"))));

        assertThatExceptionOfType(PayProcessorException.class)
                .isThrownBy(() -> processor.retrievePaymentMethod("pm_orphan"))
                .withMessageContaining("not attached to a known customer");
    }
}
