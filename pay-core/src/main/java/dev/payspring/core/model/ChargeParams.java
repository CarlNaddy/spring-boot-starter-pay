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

/**
 * Inputs for a one-off charge.
 *
 * @param amount          amount to charge (required, must be positive)
 * @param description     statement/description text, or {@code null}
 * @param paymentMethodId processor payment-method id to charge, or {@code null}
 *                        to use the customer's default
 * @param offSession      {@code true} for a merchant-initiated charge with no
 *                        customer present (affects SCA handling)
 */
public record ChargeParams(
        @NotNull Money amount,
        String description,
        String paymentMethodId,
        boolean offSession) {

    public ChargeParams {
        if (amount != null && !amount.isPositive()) {
            throw new IllegalArgumentException("charge amount must be positive: " + amount);
        }
    }
}
