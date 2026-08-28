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

import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;

/**
 * Reports {@code UP} when a cheap, side-effect-free Stripe read
 * ({@code GET /v1/balance}) succeeds, {@code DOWN} when the key is rejected or
 * Stripe is unreachable. The API key never appears in the health details — only
 * the exception class and a short message.
 */
public class PayStripeHealthIndicator implements HealthIndicator {

    private final StripeClient stripeClient;

    public PayStripeHealthIndicator(StripeClient stripeClient) {
        this.stripeClient = stripeClient;
    }

    @Override
    public Health health() {
        try {
            stripeClient.v1().balance().retrieve();
            return Health.up().withDetail("provider", "stripe").build();
        } catch (StripeException e) {
            return Health.down()
                    .withDetail("provider", "stripe")
                    .withDetail("error", e.getClass().getSimpleName())
                    .withDetail("code", e.getCode() == null ? "unknown" : e.getCode())
                    .build();
        } catch (RuntimeException e) {
            return Health.down()
                    .withDetail("provider", "stripe")
                    .withDetail("error", e.getClass().getSimpleName())
                    .build();
        }
    }
}
