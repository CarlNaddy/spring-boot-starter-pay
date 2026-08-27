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
package dev.payspring.core.processor;

import java.util.Objects;

/**
 * A caller-supplied idempotency key for a mutating {@link PaymentProcessor} call.
 * The adapter forwards it to the provider so a retried application call (e.g. a
 * double-clicked "Pay" button) does not create a second charge/customer/etc.
 *
 * <p>The key must be <em>deterministic</em> for the logical operation — derive it
 * from stable inputs, not a fresh UUID per attempt. Example:
 * {@code IdempotencyKey.of("charge", ownerId, clientRequestId)}.</p>
 *
 * <p>Pass {@code null} (or omit) when no idempotency protection is wanted.</p>
 */
public record IdempotencyKey(String value) {

    public IdempotencyKey {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("idempotency key must not be blank");
        }
    }

    /** Join the parts with {@code ':'} into one deterministic key. */
    public static IdempotencyKey of(String... parts) {
        return new IdempotencyKey(String.join(":", parts));
    }

    @Override
    public String toString() {
        return value;
    }
}
