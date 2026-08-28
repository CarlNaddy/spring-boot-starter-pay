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

import dev.payspring.core.model.ChargeParams;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.processor.IdempotencyKey;
import org.junit.jupiter.api.Test;

class StripeIdempotencyTest extends AbstractStripeWireMockTest {

    @Test
    void repeatedChargeWithSameKeySendsSameIdempotencyHeader() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/customers")).willReturn(okJson(fixture("customer_create.json"))));
        PayCustomer customer = processor.createCustomer(new CustomerParams("User", "42", "ada@example.com", "Ada"));

        wireMock.stubFor(post(urlPathEqualTo("/v1/payment_intents"))
                .willReturn(okJson(fixture("payment_intent_succeeded.json"))));
        IdempotencyKey key = IdempotencyKey.of("charge", "42", "req-1");
        ChargeParams params = new ChargeParams(Money.of(2000, "USD"), null, null, false);

        PayCharge first = processor.charge(customer, params, key);
        PayCharge second = processor.charge(customer, params, key);

        assertThat(first.getProcessorId()).isEqualTo(second.getProcessorId());
        wireMock.verify(2, postRequestedFor(urlPathEqualTo("/v1/payment_intents"))
                .withHeader("Idempotency-Key", equalTo("charge:42:req-1")));
    }

    @Test
    void readCallsSendNoIdempotencyKey() {
        wireMock.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlPathEqualTo("/v1/prices/price_basic"))
                .willReturn(okJson(fixture("price.json"))));

        processor.syncPrice("price_basic");

        wireMock.verify(com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor(
                        urlPathEqualTo("/v1/prices/price_basic"))
                .withoutHeader("Idempotency-Key"));
    }
}
