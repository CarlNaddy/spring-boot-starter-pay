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

import static org.assertj.core.api.Assertions.assertThat;

import com.stripe.StripeClient;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.PayCustomer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Live smoke test against Stripe test mode. It is <em>skipped</em> — never
 * {@code @Disabled} — when {@code STRIPE_TEST_API_KEY} is absent, so secret-less
 * PR builds stay green while a nightly/credentialed build still exercises the
 * real API.
 */
@EnabledIfEnvironmentVariable(named = "STRIPE_TEST_API_KEY", matches = ".+")
class StripeLiveSmokeTest {

    @Test
    void createsAndReadsBackACustomer() {
        StripeClient client = StripeClientFactory.create(System.getenv("STRIPE_TEST_API_KEY"));
        FakeRepositories repos = new FakeRepositories();
        StripeProcessor processor = repos.processor(client, "whsec_smoke_unused");

        PayCustomer customer = processor.createCustomer(
                new CustomerParams("SmokeTest", "1", "smoke@example.com", "Smoke Test"));

        assertThat(customer.getProcessorId()).startsWith("cus_");
        assertThat(repos.customerStore).containsKey(customer.getProcessorId());
    }
}
