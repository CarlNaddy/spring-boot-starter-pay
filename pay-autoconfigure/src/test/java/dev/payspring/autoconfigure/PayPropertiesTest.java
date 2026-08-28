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
package dev.payspring.autoconfigure;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PayPropertiesTest {

    private PayProperties withStripe(boolean enabled, String apiKey, String webhookSecret) {
        PayProperties props = new PayProperties();
        props.getStripe().setEnabled(enabled);
        props.getStripe().setApiKey(apiKey);
        props.getStripe().setWebhookSecret(webhookSecret);
        return props;
    }

    @Test
    void validConfigurationPasses() {
        assertThatCode(() -> withStripe(true, "sk_test_123", "whsec_123").validate())
                .doesNotThrowAnyException();
    }

    @Test
    void missingApiKeyWhenStripeEnabledFailsFast() {
        assertThatThrownBy(() -> withStripe(true, "  ", "whsec_123").validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("pay.stripe.api-key")
                .hasMessageContaining("pay.stripe.enabled=false");
    }

    @Test
    void missingWebhookSecretWhenEndpointEnabledFailsFast() {
        PayProperties props = withStripe(true, "sk_test_123", null);
        props.setAutoWebhookEndpoint(true);

        assertThatThrownBy(props::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("pay.stripe.webhook-secret");
    }

    @Test
    void stripeDisabledSkipsBothChecks() {
        assertThatCode(() -> withStripe(false, null, null).validate()).doesNotThrowAnyException();
    }

    @Test
    void webhookEndpointDisabledAllowsBlankSecret() {
        PayProperties props = withStripe(true, "sk_test_123", null);
        props.setAutoWebhookEndpoint(false);

        assertThatCode(props::validate).doesNotThrowAnyException();
    }

    @Test
    void timeoutsHaveSensibleDefaults() {
        PayProperties props = new PayProperties();
        assertThatCode(() -> {
            assert props.getStripe().getConnectTimeout().toMillis() == 5000;
            assert props.getStripe().getReadTimeout().toMillis() == 10000;
            assert props.getMetrics().isEnabled();
        }).doesNotThrowAnyException();
    }
}
