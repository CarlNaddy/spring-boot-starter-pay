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

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import dev.payspring.core.exception.PayCardDeclinedException;
import dev.payspring.core.model.ChargeParams;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.RefundParams;
import org.junit.jupiter.api.Test;

class StripeProcessorLifecycleTest extends AbstractStripeWireMockTest {

    private PayCustomer createCustomer() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/customers")).willReturn(okJson(fixture("customer_create.json"))));
        return processor.createCustomer(new CustomerParams("User", "42", "ada@example.com", "Ada Lovelace"));
    }

    @Test
    void createChargeRefundFully() {
        PayCustomer customer = createCustomer();
        assertThat(customer.getProcessor()).isEqualTo("stripe");
        assertThat(customer.getProcessorId()).isEqualTo("cus_test123");

        wireMock.stubFor(post(urlPathEqualTo("/v1/payment_intents"))
                .willReturn(okJson(fixture("payment_intent_succeeded.json"))));
        PayCharge charge = processor.charge(customer, new ChargeParams(Money.of(2000, "USD"), "Order 1", null, false));
        assertThat(charge.getStatus()).isEqualTo(PayCharge.ChargeStatus.SUCCEEDED);
        assertThat(charge.getProcessorId()).isEqualTo("pi_test_succeeded");

        wireMock.stubFor(post(urlPathEqualTo("/v1/refunds")).willReturn(okJson(fixture("refund.json"))));
        PayCharge refunded = processor.refund(charge, RefundParams.full());

        assertThat(refunded.getStatus()).isEqualTo(PayCharge.ChargeStatus.REFUNDED);
        assertThat(repos.charges.findByProcessorId("pi_test_succeeded")).hasValueSatisfying(row -> {
            assertThat(row.getStatus()).isEqualTo(PayCharge.ChargeStatus.REFUNDED);
            assertThat(row.getAmountRefunded()).isEqualTo(Money.of(2000, "USD"));
        });
    }

    @Test
    void partialRefundLeavesChargePartiallyRefunded() {
        PayCustomer customer = createCustomer();
        wireMock.stubFor(post(urlPathEqualTo("/v1/payment_intents"))
                .willReturn(okJson(fixture("payment_intent_succeeded.json"))));
        PayCharge charge = processor.charge(customer, new ChargeParams(Money.of(2000, "USD"), null, null, false));

        wireMock.stubFor(post(urlPathEqualTo("/v1/refunds")).willReturn(okJson(fixture("refund.json"))));
        PayCharge refunded = processor.refund(charge, new RefundParams(Money.of(500, "USD"), "requested_by_customer"));

        assertThat(refunded.getStatus()).isEqualTo(PayCharge.ChargeStatus.PARTIALLY_REFUNDED);
        assertThat(refunded.getAmountRefunded()).isEqualTo(Money.of(500, "USD"));
    }

    @Test
    void scaChargeReturnsRequiresActionWithClientSecret() {
        PayCustomer customer = createCustomer();
        wireMock.stubFor(post(urlPathEqualTo("/v1/payment_intents"))
                .willReturn(okJson(fixture("payment_intent_requires_action.json"))));

        PayCharge charge = processor.charge(customer, new ChargeParams(Money.of(2000, "USD"), null, null, false));

        assertThat(charge.getStatus()).isEqualTo(PayCharge.ChargeStatus.REQUIRES_ACTION);
        assertThat(charge.getClientSecret()).isEqualTo("pi_test_sca_secret_abc");
    }

    @Test
    void declinedCardBecomesPayCardDeclinedException() {
        PayCustomer customer = createCustomer();
        wireMock.stubFor(post(urlPathEqualTo("/v1/payment_intents")).willReturn(aResponse()
                .withStatus(402)
                .withHeader("Content-Type", "application/json")
                .withBody(fixture("card_declined.json"))));

        assertThatExceptionOfType(PayCardDeclinedException.class)
                .isThrownBy(() -> processor.charge(customer,
                        new ChargeParams(Money.of(2000, "USD"), null, null, false)))
                .satisfies(e -> {
                    assertThat(e.getProcessor()).isEqualTo("stripe");
                    assertThat(e.getDeclineCode()).isEqualTo("generic_decline");
                });
    }
}
