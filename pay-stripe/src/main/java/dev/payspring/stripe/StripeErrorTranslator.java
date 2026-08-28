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

import com.stripe.exception.CardException;
import com.stripe.exception.StripeException;
import com.stripe.model.StripeError;
import dev.payspring.core.exception.PayCardDeclinedException;
import dev.payspring.core.exception.PayException;
import dev.payspring.core.exception.PayProcessorException;

/**
 * Turns a {@code com.stripe.*} exception into a {@code pay-core} exception so no
 * Stripe SDK type escapes the module. Every {@code catch (StripeException)} in
 * {@link StripeProcessor} routes through {@link #translate(StripeException)}.
 *
 * <ul>
 *   <li>{@link CardException} → {@link PayCardDeclinedException} carrying the
 *       decline code (falling back to the error code).</li>
 *   <li>Every other {@link StripeException} — rate limit, connection, invalid
 *       request, authentication, generic API — → {@link PayProcessorException}
 *       with {@code processor = "stripe"} and the raw provider code preserved.</li>
 * </ul>
 */
public class StripeErrorTranslator {

    /** Processor key used on every translated exception. */
    public static final String PROCESSOR = "stripe";

    public PayException translate(StripeException e) {
        StripeError error = e.getStripeError();
        if (e instanceof CardException card) {
            String declineCode = firstNonNull(card.getDeclineCode(),
                    error != null ? error.getDeclineCode() : null, rawCode(e));
            return new PayCardDeclinedException(PROCESSOR, declineCode, messageOf(e), e);
        }
        return new PayProcessorException(PROCESSOR, rawCode(e), messageOf(e), e);
    }

    private static String rawCode(StripeException e) {
        if (e.getCode() != null) {
            return e.getCode();
        }
        return e.getStripeError() != null ? e.getStripeError().getCode() : null;
    }

    private static String firstNonNull(String... values) {
        for (String value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private static String messageOf(StripeException e) {
        String message = e.getUserMessage() != null ? e.getUserMessage() : e.getMessage();
        return message != null ? message : e.getClass().getSimpleName();
    }
}
