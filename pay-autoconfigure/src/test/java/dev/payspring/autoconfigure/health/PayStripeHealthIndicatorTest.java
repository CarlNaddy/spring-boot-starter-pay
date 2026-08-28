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
package dev.payspring.autoconfigure.health;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.stripe.StripeClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;

class PayStripeHealthIndicatorTest {

    private static final String SECRET_KEY = "sk_test_supersecretvalue";

    private WireMockServer wireMock;
    private PayStripeHealthIndicator indicator;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(options().dynamicPort());
        wireMock.start();
        StripeClient client = StripeClient.builder()
                .setApiKey(SECRET_KEY)
                .setApiBase("http://localhost:" + wireMock.port())
                .setMaxNetworkRetries(0)
                .build();
        indicator = new PayStripeHealthIndicator(client);
    }

    @AfterEach
    void tearDown() {
        wireMock.stop();
    }

    @Test
    void reportsUpWhenBalanceReadSucceeds() {
        wireMock.stubFor(get(urlPathEqualTo("/v1/balance"))
                .willReturn(okJson("{\"object\":\"balance\",\"available\":[],\"pending\":[]}")));

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("provider", "stripe");
    }

    @Test
    void reportsDownWithNoKeyLeakWhenStripeReturns401() {
        wireMock.stubFor(get(urlPathEqualTo("/v1/balance")).willReturn(aResponse()
                .withStatus(401)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":{\"type\":\"invalid_request_error\",\"code\":\"api_key_expired\","
                        + "\"message\":\"Invalid API Key provided\"}}")));

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails().toString()).doesNotContain(SECRET_KEY).doesNotContain("supersecret");
        assertThat(health.getDetails()).containsEntry("error", "AuthenticationException");
    }
}
