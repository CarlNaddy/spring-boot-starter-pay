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
package dev.payspring.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class PayAuthSettingsTest {

    @Test
    void defaultsMatchTheDocumentedValues() {
        PayAuthSettings settings = PayAuthSettings.withDefaults("https://app.example.com");

        assertThat(settings.minPasswordLength()).isEqualTo(12);
        assertThat(settings.requireEmailVerification()).isTrue();
        assertThat(settings.emailVerificationTtl()).isEqualTo(Duration.ofHours(24));
        assertThat(settings.passwordResetTtl()).isEqualTo(Duration.ofMinutes(30));
        assertThat(settings.resendCooldown()).isEqualTo(Duration.ofSeconds(60));
        assertThat(settings.lockoutMaxAttempts()).isEqualTo(5);
        assertThat(settings.lockoutDuration()).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void linkTrimsTrailingSlashesFromTheBaseUrl() {
        assertThat(PayAuthSettings.withDefaults("https://app.example.com///").link("/pay/auth/verify"))
                .isEqualTo("https://app.example.com/pay/auth/verify");
        assertThat(PayAuthSettings.withDefaults(null).link("/x")).isEqualTo("/x");
    }
}
