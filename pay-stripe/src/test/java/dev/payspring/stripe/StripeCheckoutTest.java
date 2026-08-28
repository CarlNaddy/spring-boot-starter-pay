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

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.payspring.core.model.CheckoutMode;
import dev.payspring.core.model.CheckoutParams;
import dev.payspring.core.model.CheckoutSession;
import dev.payspring.core.model.CheckoutUrls;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.PayCustomer;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StripeCheckoutTest extends AbstractStripeWireMockTest {

    private static final CheckoutUrls DEFAULTS =
            new CheckoutUrls("https://app/ok", "https://app/no", "https://app/account");

    private StripeProcessor checkoutProcessor;
    private PayCustomer customer;

    @BeforeEach
    void setUpCheckout() {
        checkoutProcessor = repos.processor(client, WEBHOOK_SECRET, DEFAULTS);
        wireMock.stubFor(post(urlPathEqualTo("/v1/customers")).willReturn(okJson(fixture("customer_create.json"))));
        customer = checkoutProcessor.createCustomer(new CustomerParams("Team", "9", "team@example.com", "Team"));
    }

    @Test
    void subscriptionCheckoutReturnsAHostedUrl() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/checkout/sessions"))
                .willReturn(okJson(fixture("checkout_session_subscription.json"))));

        CheckoutSession session = checkoutProcessor.createCheckoutSession(customer,
                CheckoutParams.subscription("price_basic", null, null));

        assertThat(session.url()).startsWith("https://checkout.stripe.com/");
        assertThat(session.mode()).isEqualTo(CheckoutMode.SUBSCRIPTION);
        assertThat(session.paymentStatus()).isEqualTo("unpaid");
    }

    @Test
    void setupCheckoutNeedsNoLineItems() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/checkout/sessions"))
                .willReturn(okJson(fixture("checkout_session_setup.json"))));

        CheckoutSession session = checkoutProcessor.createCheckoutSession(customer, CheckoutParams.setup(null, null));

        assertThat(session.mode()).isEqualTo(CheckoutMode.SETUP);
        assertThat(session.url()).isNotBlank();
    }

    @Test
    void checkoutForwardsOwnerMetadataAndAStableIdempotencyKey() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/checkout/sessions"))
                .willReturn(okJson(fixture("checkout_session_subscription.json"))));
        CheckoutParams params = new CheckoutParams(CheckoutMode.SUBSCRIPTION,
                List.of(dev.payspring.core.model.CheckoutLineItem.of("price_basic")),
                null, null, null, false, "order-7", Map.of());

        checkoutProcessor.createCheckoutSession(customer, params);
        checkoutProcessor.createCheckoutSession(customer, params);

        wireMock.verify(2, postRequestedFor(urlPathEqualTo("/v1/checkout/sessions"))
                .withHeader("Idempotency-Key", equalTo("checkout:cus_test123:order-7"))
                .withRequestBody(com.github.tomakehurst.wiremock.client.WireMock
                        .containing("metadata[ownerType]=Team")));
    }

    @Test
    void missingUrlsWithNoDefaultsFailFast() {
        StripeProcessor noDefaults = repos.processor(client, WEBHOOK_SECRET);

        assertThatThrownBy(() -> noDefaults.createCheckoutSession(customer,
                CheckoutParams.subscription("price_basic", null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("pay.checkout.default-success-url");
    }

    @Test
    void billingPortalSessionReturnsAUrlAndFallsBackToTheDefaultReturnUrl() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/billing_portal/sessions"))
                .willReturn(okJson(fixture("billing_portal_session.json"))));

        var portal = checkoutProcessor.createBillingPortalSession(customer, null);

        assertThat(portal.url()).startsWith("https://billing.stripe.com/");
        wireMock.verify(postRequestedFor(urlPathEqualTo("/v1/billing_portal/sessions"))
                .withRequestBody(com.github.tomakehurst.wiremock.client.WireMock
                        .containing("return_url=https%3A%2F%2Fapp%2Faccount")));
    }
}
