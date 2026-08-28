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

/**
 * Fallback redirect URLs for hosted flows, from {@code pay.checkout.*}. A
 * processor uses the per-call value when present, otherwise the matching field
 * here, otherwise fails fast.
 *
 * @param successUrl      default Checkout success URL, or {@code null}
 * @param cancelUrl       default Checkout cancel URL, or {@code null}
 * @param portalReturnUrl default Billing Portal return URL, or {@code null}
 */
public record CheckoutUrls(String successUrl, String cancelUrl, String portalReturnUrl) {

    /** No defaults configured. */
    public static final CheckoutUrls EMPTY = new CheckoutUrls(null, null, null);

    /** {@code override} if non-blank, else {@link #successUrl()}, else throw. */
    public String requireSuccessUrl(String override) {
        return require(override, successUrl, "success", "pay.checkout.default-success-url");
    }

    /** {@code override} if non-blank, else {@link #cancelUrl()}, else throw. */
    public String requireCancelUrl(String override) {
        return require(override, cancelUrl, "cancel", "pay.checkout.default-cancel-url");
    }

    /** {@code override} if non-blank, else {@link #portalReturnUrl()}, else throw. */
    public String requirePortalReturnUrl(String override) {
        return require(override, portalReturnUrl, "portal return", "pay.checkout.default-portal-return-url");
    }

    private static String require(String override, String fallback, String what, String property) {
        if (override != null && !override.isBlank()) {
            return override;
        }
        if (fallback != null && !fallback.isBlank()) {
            return fallback;
        }
        throw new IllegalStateException("No " + what + " URL: pass one in the request or set " + property);
    }
}
