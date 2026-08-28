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

import static org.assertj.core.api.Assertions.assertThat;

import com.stripe.exception.ApiConnectionException;
import com.stripe.exception.AuthenticationException;
import com.stripe.exception.CardException;
import com.stripe.exception.InvalidRequestException;
import com.stripe.exception.RateLimitException;
import com.stripe.model.StripeError;
import dev.payspring.core.exception.PayCardDeclinedException;
import dev.payspring.core.exception.PayException;
import dev.payspring.core.exception.PayProcessorException;
import org.junit.jupiter.api.Test;

class StripeErrorTranslatorTest {

    private final StripeErrorTranslator translator = new StripeErrorTranslator();

    @Test
    void cardExceptionBecomesPayCardDeclined() {
        CardException e = new CardException("Your card was declined.", "req_1", "card_declined",
                "number", "generic_decline", "charge_1", 402, null);

        PayException translated = translator.translate(e);

        assertThat(translated).isInstanceOfSatisfying(PayCardDeclinedException.class, ex -> {
            assertThat(ex.getProcessor()).isEqualTo("stripe");
            assertThat(ex.getDeclineCode()).isEqualTo("generic_decline");
            assertThat(ex.getCause()).isSameAs(e);
        });
    }

    @Test
    void rateLimitBecomesPayProcessorExceptionWithRawCode() {
        RateLimitException e = new RateLimitException("Too many requests", "req_2", "rate_limit", null, 429, null);
        StripeError error = new StripeError();
        error.setCode("rate_limit");
        e.setStripeError(error);

        PayException translated = translator.translate(e);

        assertThat(translated).isInstanceOfSatisfying(PayProcessorException.class, ex -> {
            assertThat(ex.getProcessor()).isEqualTo("stripe");
            assertThat(ex.getRawCode()).isEqualTo("rate_limit");
        });
    }

    @Test
    void connectionAuthAndInvalidRequestAllBecomePayProcessorException() {
        assertThat(translator.translate(new ApiConnectionException("down")))
                .isInstanceOf(PayProcessorException.class);
        assertThat(translator.translate(
                new AuthenticationException("bad key", "req_3", "invalid_api_key", 401)))
                .isInstanceOf(PayProcessorException.class);
        assertThat(translator.translate(
                new InvalidRequestException("no such price", "price", "req_4", "resource_missing", 400, null)))
                .isInstanceOfSatisfying(PayProcessorException.class,
                        ex -> assertThat(ex.getRawCode()).isEqualTo("resource_missing"));
    }
}
