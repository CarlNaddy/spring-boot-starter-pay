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

import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.net.Webhook;
import dev.payspring.core.exception.PayInvalidWebhookSignatureException;

/**
 * Verifies an inbound Stripe webhook against the configured signing secret and
 * returns the parsed {@link Event}. The raw request body is passed straight to
 * {@link Webhook#constructEvent} — it is never parsed or re-serialized first, so
 * the HMAC is computed over exactly the bytes Stripe signed.
 */
public class StripeWebhookVerifier {

    private final String webhookSecret;

    /**
     * @param webhookSecret the {@code whsec_…} endpoint secret from the Stripe dashboard
     * @throws IllegalStateException if it is null or blank (fail fast rather than
     *     accept every unsigned payload)
     */
    public StripeWebhookVerifier(String webhookSecret) {
        if (webhookSecret == null || webhookSecret.isBlank()) {
            throw new IllegalStateException(
                    "pay.stripe.webhook-secret must be set before Stripe webhooks can be verified");
        }
        this.webhookSecret = webhookSecret;
    }

    /**
     * @param rawBody         the exact bytes received on the request, as a string
     * @param signatureHeader the value of the {@code Stripe-Signature} header
     * @return the verified event
     * @throws PayInvalidWebhookSignatureException if the signature does not match
     */
    public Event verify(String rawBody, String signatureHeader) {
        try {
            return Webhook.constructEvent(rawBody, signatureHeader, webhookSecret);
        } catch (SignatureVerificationException e) {
            throw new PayInvalidWebhookSignatureException(
                    "Stripe webhook signature verification failed", e);
        }
    }
}
