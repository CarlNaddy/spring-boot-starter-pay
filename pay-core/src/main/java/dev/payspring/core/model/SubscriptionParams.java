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

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

/**
 * Inputs for creating a subscription.
 *
 * @param name            stable slug for this subscription on the customer
 *                        ("default", "pro", …)
 * @param priceId         processor price/plan id
 * @param trialDays       trial length in days, or {@code null} for no trial
 * @param quantity        seat/unit count, or {@code null} for 1
 * @param paymentMethodId processor payment-method id to bill, or {@code null} to
 *                        use the customer's default
 */
public record SubscriptionParams(
        @NotBlank String name,
        @NotBlank String priceId,
        @Positive Integer trialDays,
        @Positive Long quantity,
        String paymentMethodId) {

    public SubscriptionParams(String name, String priceId) {
        this(name, priceId, null, null, null);
    }
}
