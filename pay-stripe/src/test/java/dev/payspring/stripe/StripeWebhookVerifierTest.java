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
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stripe.model.Event;
import dev.payspring.core.exception.PayInvalidWebhookSignatureException;
import org.junit.jupiter.api.Test;

class StripeWebhookVerifierTest {

    private static final String SECRET = "whsec_unit_secret";
    private static final String BODY = """
            {"id":"evt_1","object":"event","api_version":"2024-06-20","created":1733000000,\
            "type":"customer.subscription.deleted",\
            "data":{"object":{"id":"sub_1","object":"subscription","customer":"cus_1"}}}""";

    @Test
    void blankSecretFailsFast() {
        assertThatThrownBy(() -> new StripeWebhookVerifier("  "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("pay.stripe.webhook-secret");
    }

    @Test
    void validSignatureReturnsEvent() {
        StripeWebhookVerifier verifier = new StripeWebhookVerifier(SECRET);
        String signature = StripeSignatures.header(BODY, SECRET);

        Event event = verifier.verify(BODY, signature);

        assertThat(event.getId()).isEqualTo("evt_1");
        assertThat(event.getType()).isEqualTo("customer.subscription.deleted");
    }

    @Test
    void tamperedBodyThrows() {
        StripeWebhookVerifier verifier = new StripeWebhookVerifier(SECRET);
        String signature = StripeSignatures.header(BODY, SECRET);
        String tampered = BODY.replace("sub_1", "sub_hacked");

        assertThatExceptionOfType(PayInvalidWebhookSignatureException.class)
                .isThrownBy(() -> verifier.verify(tampered, signature));
    }

    @Test
    void wrongSecretThrows() {
        StripeWebhookVerifier verifier = new StripeWebhookVerifier(SECRET);
        String signature = StripeSignatures.header(BODY, "whsec_a_different_secret");

        assertThatExceptionOfType(PayInvalidWebhookSignatureException.class)
                .isThrownBy(() -> verifier.verify(BODY, signature));
    }
}
