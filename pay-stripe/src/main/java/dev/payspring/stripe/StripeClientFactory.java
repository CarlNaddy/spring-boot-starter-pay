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

import com.stripe.StripeClient;

/**
 * Builds the single {@link StripeClient} instance the {@link StripeProcessor}
 * uses for every call. This is the only supported way to configure the Stripe
 * SDK in this library — nothing ever assigns {@code com.stripe.Stripe.apiKey} or
 * any other SDK global, so SDK state stays per-processor (clean test isolation
 * and multi-account setups).
 *
 * <p>The Stripe API version is pinned by the {@code stripe-java} artifact itself
 * ({@code com.stripe.Stripe.API_VERSION}); the SDK sends it on every request and
 * the builder deliberately exposes no override.</p>
 */
public final class StripeClientFactory {

    private StripeClientFactory() {
    }

    /**
     * @param apiKey           the secret API key ({@code sk_live_…} / {@code sk_test_…}); required
     * @param connectTimeoutMs connect timeout in milliseconds, or {@code null} for the SDK default
     * @param readTimeoutMs    read timeout in milliseconds, or {@code null} for the SDK default
     * @throws IllegalStateException if {@code apiKey} is null or blank
     */
    public static StripeClient create(String apiKey, Integer connectTimeoutMs, Integer readTimeoutMs) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "pay.stripe.api-key must be set to a Stripe secret key before the Stripe processor can be used");
        }
        StripeClient.StripeClientBuilder builder = StripeClient.builder().setApiKey(apiKey);
        if (connectTimeoutMs != null) {
            builder.setConnectTimeout(connectTimeoutMs);
        }
        if (readTimeoutMs != null) {
            builder.setReadTimeout(readTimeoutMs);
        }
        return builder.build();
    }

    /** Convenience overload with SDK-default timeouts. */
    public static StripeClient create(String apiKey) {
        return create(apiKey, null, null);
    }
}
