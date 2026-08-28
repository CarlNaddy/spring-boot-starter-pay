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

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.stripe.StripeClient;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/**
 * Base class for the offline Stripe adapter tests: a per-test WireMock server, a
 * {@link StripeClient} pointed at it, and the in-memory {@link FakeRepositories}.
 * No network, no Stripe credentials.
 */
abstract class AbstractStripeWireMockTest {

    static final String WEBHOOK_SECRET = "whsec_test_secret";

    protected WireMockServer wireMock;
    protected StripeClient client;
    protected FakeRepositories repos;
    protected StripeProcessor processor;

    @BeforeEach
    void startWireMock() {
        wireMock = new WireMockServer(options().dynamicPort());
        wireMock.start();
        client = StripeClient.builder()
                .setApiKey("sk_test_dummy")
                .setApiBase("http://localhost:" + wireMock.port())
                .setMaxNetworkRetries(0)
                .build();
        repos = new FakeRepositories();
        processor = repos.processor(client, WEBHOOK_SECRET);
    }

    @AfterEach
    void stopWireMock() {
        wireMock.stop();
    }

    protected static String fixture(String name) {
        try (var in = AbstractStripeWireMockTest.class.getResourceAsStream("/stripe/" + name)) {
            if (in == null) {
                throw new IllegalStateException("missing test fixture: stripe/" + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
