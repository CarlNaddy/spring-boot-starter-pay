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
package dev.payspring.core.model;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;

/**
 * Inputs for a hosted Checkout session. The provider hosts the page; no card data
 * touches the application.
 *
 * @param mode                {@code PAYMENT} / {@code SUBSCRIPTION} / {@code SETUP} (required)
 * @param lineItems           price + quantity lines; must be non-empty unless {@code mode == SETUP}
 * @param successUrl          where to send the customer on success, or {@code null} to
 *                            fall back to {@code pay.checkout.default-success-url}
 * @param cancelUrl           where to send the customer on cancel, or {@code null} to
 *                            fall back to {@code pay.checkout.default-cancel-url}
 * @param trialPeriodDays     trial length for a {@code SUBSCRIPTION} checkout, or {@code null}
 * @param allowPromotionCodes show the promotion-code field on the hosted page
 * @param clientReferenceId   an app-side correlation id echoed back on the webhook;
 *                            also seeds the idempotency key
 * @param metadata            extra key/value pairs stored on the session
 */
public record CheckoutParams(
        @NotNull CheckoutMode mode,
        List<CheckoutLineItem> lineItems,
        String successUrl,
        String cancelUrl,
        Integer trialPeriodDays,
        boolean allowPromotionCodes,
        String clientReferenceId,
        Map<String, String> metadata) {

    public CheckoutParams {
        if (mode == null) {
            throw new IllegalArgumentException("mode is required");
        }
        lineItems = lineItems == null ? List.of() : List.copyOf(lineItems);
        metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
        if (mode != CheckoutMode.SETUP && lineItems.isEmpty()) {
            throw new IllegalArgumentException("lineItems must be non-empty for mode " + mode);
        }
        if (trialPeriodDays != null && trialPeriodDays <= 0) {
            throw new IllegalArgumentException("trialPeriodDays must be positive: " + trialPeriodDays);
        }
    }

    /** A subscription checkout for a single price. */
    public static CheckoutParams subscription(String priceId, String successUrl, String cancelUrl) {
        return new CheckoutParams(CheckoutMode.SUBSCRIPTION, List.of(CheckoutLineItem.of(priceId)),
                successUrl, cancelUrl, null, false, null, Map.of());
    }

    /** A one-off payment checkout for a single price. */
    public static CheckoutParams payment(String priceId, String successUrl, String cancelUrl) {
        return new CheckoutParams(CheckoutMode.PAYMENT, List.of(CheckoutLineItem.of(priceId)),
                successUrl, cancelUrl, null, false, null, Map.of());
    }

    /** A card-on-file checkout with no line items. */
    public static CheckoutParams setup(String successUrl, String cancelUrl) {
        return new CheckoutParams(CheckoutMode.SETUP, List.of(),
                successUrl, cancelUrl, null, false, null, Map.of());
    }
}
