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
 * No {@code PaymentProcessor} is registered under the requested name. Thrown by
 * {@code PaymentProcessorRegistry.get(String)} (and, transitively, by
 * {@code forCustomer} when a {@code PayCustomer} references a processor that is
 * no longer wired in). Lookup is case-insensitive, so the failure means the name
 * genuinely has no adapter — not merely a casing mismatch.
 */
public class NoSuchPaymentProcessorException extends PayException {

    public NoSuchPaymentProcessorException(String message) {
        super(message);
    }
}
