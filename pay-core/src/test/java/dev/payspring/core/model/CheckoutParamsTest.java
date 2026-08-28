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
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CheckoutParamsTest {

    @Test
    void setupModeNeedsNoLineItems() {
        assertThatCode(() -> CheckoutParams.setup("s", "c")).doesNotThrowAnyException();
        assertThat(CheckoutParams.setup("s", "c").lineItems()).isEmpty();
    }

    @Test
    void paymentAndSubscriptionModesRequireLineItems() {
        assertThatThrownBy(() -> new CheckoutParams(CheckoutMode.SUBSCRIPTION, List.of(),
                "s", "c", null, false, null, Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("lineItems");
    }

    @Test
    void lineItemsAndMetadataAreDefensivelyCopiedAndImmutable() {
        CheckoutParams params = CheckoutParams.subscription("price_1", "s", "c");
        assertThatThrownBy(() -> params.lineItems().add(CheckoutLineItem.of("x")))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> params.metadata().put("k", "v"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void trialDaysMustBePositive() {
        assertThatThrownBy(() -> new CheckoutParams(CheckoutMode.SUBSCRIPTION,
                List.of(CheckoutLineItem.of("p")), "s", "c", 0, false, null, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void checkoutUrlsFallBackThenFailFast() {
        CheckoutUrls defaults = new CheckoutUrls("https://default/ok", null, null);
        assertThat(defaults.requireSuccessUrl("https://call/ok")).isEqualTo("https://call/ok");
        assertThat(defaults.requireSuccessUrl(null)).isEqualTo("https://default/ok");
        assertThatThrownBy(() -> defaults.requireCancelUrl(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("pay.checkout.default-cancel-url");
    }
}
