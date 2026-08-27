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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import dev.payspring.core.exception.CurrencyMismatchException;
import dev.payspring.core.exception.PayCardDeclinedException;
import dev.payspring.core.exception.PayCustomerNotFoundException;
import dev.payspring.core.exception.PayInvalidWebhookSignatureException;
import dev.payspring.core.exception.PayProcessorException;
import dev.payspring.core.processor.IdempotencyKey;
import dev.payspring.core.processor.SetupIntentResult;
import org.junit.jupiter.api.Test;

class ParamsAndValueTypesTest {

    @Test
    void chargeParamsRejectsNonPositiveAmount() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ChargeParams(Money.of(0, "USD"), null, null, false));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ChargeParams(Money.of(-1, "USD"), null, null, false));
        assertThat(new ChargeParams(Money.of(1, "USD"), "d", "pm", true).offSession()).isTrue();
        // null amount is allowed through the compact constructor (Bean Validation catches it later)
        assertThat(new ChargeParams(null, null, null, false).amount()).isNull();
    }

    @Test
    void refundParamsFullFactory() {
        assertThat(RefundParams.full().amount()).isNull();
        assertThat(RefundParams.full().reason()).isNull();
        assertThat(new RefundParams(Money.of(5, "USD"), "duplicate").reason()).isEqualTo("duplicate");
    }

    @Test
    void subscriptionParamsShortConstructor() {
        SubscriptionParams p = new SubscriptionParams("default", "price_1");
        assertThat(p.name()).isEqualTo("default");
        assertThat(p.priceId()).isEqualTo("price_1");
        assertThat(p.trialDays()).isNull();
        assertThat(p.quantity()).isNull();
        assertThat(new SubscriptionParams("pro", "p", 14, 3L, "pm").trialDays()).isEqualTo(14);
    }

    @Test
    void customerParamsAccessors() {
        CustomerParams p = new CustomerParams("User", "1", "a@b.com", "Ada");
        assertThat(p.ownerType()).isEqualTo("User");
        assertThat(p.email()).isEqualTo("a@b.com");
        assertThat(p.name()).isEqualTo("Ada");
    }

    @Test
    void idempotencyKey() {
        assertThat(IdempotencyKey.of("charge", "42", "req-1")).hasToString("charge:42:req-1");
        assertThat(new IdempotencyKey("k").value()).isEqualTo("k");
        assertThatNullPointerException().isThrownBy(() -> new IdempotencyKey(null));
        assertThatIllegalArgumentException().isThrownBy(() -> new IdempotencyKey("  "));
    }

    @Test
    void setupIntentResult() {
        SetupIntentResult r = new SetupIntentResult("secret", "seti_1");
        assertThat(r.clientSecret()).isEqualTo("secret");
        assertThat(r.processorId()).isEqualTo("seti_1");
    }

    @Test
    void exceptionHierarchy() {
        PayProcessorException base = new PayProcessorException("stripe", "rate_limit", "slow down");
        assertThat(base.getProcessor()).isEqualTo("stripe");
        assertThat(base.getRawCode()).isEqualTo("rate_limit");

        PayCardDeclinedException declined =
                new PayCardDeclinedException("stripe", "insufficient_funds", "declined", new RuntimeException());
        assertThat(declined.getDeclineCode()).isEqualTo("insufficient_funds");
        assertThat(declined).isInstanceOf(PayProcessorException.class);
        assertThat(declined.getCause()).isNotNull();

        assertThat(new CurrencyMismatchException("USD", "EUR")).hasMessageContaining("USD").hasMessageContaining("EUR");
        assertThat(new PayCustomerNotFoundException("nope")).hasMessage("nope");
        assertThat(new PayInvalidWebhookSignatureException("bad", new RuntimeException()).getCause()).isNotNull();
        assertThat(new PayInvalidWebhookSignatureException("bad")).hasMessage("bad");
    }
}
