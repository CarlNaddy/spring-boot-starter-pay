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

import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.model.PayPaymentMethod;
import dev.payspring.core.model.PayPrice;
import dev.payspring.core.processor.SetupIntentResult;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StripeProcessorMiscTest extends AbstractStripeWireMockTest {

    private PayCustomer customer;

    @BeforeEach
    void createCustomer() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/customers")).willReturn(okJson(fixture("customer_create.json"))));
        customer = processor.createCustomer(new CustomerParams("User", "42", "ada@example.com", "Ada"));
    }

    @Test
    void findOrCreateCustomerReusesTheStoredRow() {
        PayCustomer again = processor.findOrCreateCustomer(new CustomerParams("User", "42", "ada@example.com", "Ada"));
        assertThat(again.getProcessorId()).isEqualTo(customer.getProcessorId());
        // Only the first createCustomer hit Stripe.
        wireMock.verify(1, com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor(
                urlPathEqualTo("/v1/customers")));
    }

    @Test
    void updateCustomerPushesDriftAndPersists() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/customers/cus_test123"))
                .willReturn(okJson(fixture("customer_create.json"))));

        PayCustomer updated = processor.updateCustomer(customer,
                new CustomerParams("User", "42", "ada@newmail.com", "Ada L."));

        assertThat(updated.getEmail()).isEqualTo("ada@example.com"); // from the (stubbed) Stripe response
        assertThat(repos.customerStore).containsKey("cus_test123");
    }

    @Test
    void createSetupIntentReturnsClientSecretAndId() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/setup_intents"))
                .willReturn(okJson(fixture("setup_intent.json"))));

        SetupIntentResult result = processor.createSetupIntent(customer);

        assertThat(result.clientSecret()).isEqualTo("seti_test_1_secret_xyz");
        assertThat(result.processorId()).isEqualTo("seti_test_1");
    }

    @Test
    void retrievePaymentMethodUpsertsLocalRow() {
        wireMock.stubFor(get(urlPathEqualTo("/v1/payment_methods/pm_test_1"))
                .willReturn(okJson(fixture("payment_method.json"))));

        PayPaymentMethod pm = processor.retrievePaymentMethod("pm_test_1");

        assertThat(pm.getBrand()).isEqualTo("visa");
        assertThat(pm.getLast4()).isEqualTo("4242");
        assertThat(pm.getType()).isEqualTo(PayPaymentMethod.PaymentMethodType.CARD);
    }

    @Test
    void syncPriceUpsertsLocalCache() {
        wireMock.stubFor(get(urlPathEqualTo("/v1/prices/price_basic"))
                .willReturn(okJson(fixture("price.json"))));

        PayPrice price = processor.syncPrice("price_basic");

        assertThat(price.getUnitAmount()).isEqualTo(Money.of(1500, "USD"));
        assertThat(price.getInterval()).isEqualTo(PayPrice.PriceInterval.MONTH);
        assertThat(price.getProductId()).isEqualTo("prod_test");
    }

    @Test
    void listInvoicesUpsertsEachRow() {
        wireMock.stubFor(get(urlPathEqualTo("/v1/invoices"))
                .willReturn(okJson(fixture("invoice_list.json"))));

        List<PayInvoice> invoices = processor.listInvoices(customer);

        assertThat(invoices).singleElement().satisfies(inv -> {
            assertThat(inv.getProcessorId()).isEqualTo("in_test_1");
            assertThat(inv.getStatus()).isEqualTo("paid");
            assertThat(inv.getAmountPaid()).isEqualTo(Money.of(1500, "USD"));
        });
    }

    @Test
    void parseWebhookVerifiesAndNormalizes() {
        String body = "{\"id\":\"evt_p\",\"object\":\"event\",\"api_version\":\"2024-06-20\","
                + "\"created\":1733000000,\"type\":\"customer.subscription.updated\","
                + "\"data\":{\"object\":{\"id\":\"sub_test_1\",\"object\":\"subscription\",\"customer\":\"cus_test123\"}}}";
        String signature = StripeSignatures.header(body, WEBHOOK_SECRET);

        PayWebhookEvent event = processor.parseWebhook(body, signature);

        assertThat(event.type()).isEqualTo(PayWebhookEvent.Type.SUBSCRIPTION_UPDATED);
        assertThat(event.id(PayWebhookEvent.SUBSCRIPTION_ID)).isEqualTo("sub_test_1");
    }
}
