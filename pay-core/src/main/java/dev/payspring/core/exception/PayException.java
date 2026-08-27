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
package dev.payspring.core.exception;

/**
 * Base type for every exception this library raises. Unchecked, so it never
 * forces {@code throws} clauses on the {@code PaymentProcessor} contract.
 *
 * <p>Consuming code can catch this to handle "anything the payments layer threw",
 * or catch a more specific subtype ({@link PayCardDeclinedException},
 * {@link PayCustomerNotFoundException}, …). No subtype ever exposes a payment
 * provider SDK class in its API.</p>
 */
public abstract class PayException extends RuntimeException {

    protected PayException(String message) {
        super(message);
    }

    protected PayException(String message, Throwable cause) {
        super(message, cause);
    }
}
