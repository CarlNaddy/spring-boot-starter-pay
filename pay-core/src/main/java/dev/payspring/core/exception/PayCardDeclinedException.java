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
 * A charge failed because the card was declined. The raw provider decline code
 * (e.g. {@code "insufficient_funds"}, {@code "card_declined"}) is available via
 * {@link #getRawCode()}.
 */
public class PayCardDeclinedException extends PayProcessorException {

    public PayCardDeclinedException(String processor, String declineCode, String message, Throwable cause) {
        super(processor, declineCode, message, cause);
    }

    public PayCardDeclinedException(String processor, String declineCode, String message) {
        super(processor, declineCode, message, null);
    }

    /** Alias for {@link #getRawCode()} — the card decline code. */
    public String getDeclineCode() {
        return getRawCode();
    }
}
