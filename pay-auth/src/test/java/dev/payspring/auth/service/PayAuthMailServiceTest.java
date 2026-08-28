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
package dev.payspring.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import dev.payspring.auth.AuthFixtures;
import dev.payspring.auth.model.PayUser;
import dev.payspring.mail.PayEmail;
import dev.payspring.mail.PayEmailSender;
import dev.payspring.mail.PayMailTemplates;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PayAuthMailServiceTest {

    private final PayEmailSender sender = mock(PayEmailSender.class);
    private final PayAuthMailService mail =
            new PayAuthMailService(sender, new PayMailTemplates(), AuthFixtures.settings());

    @Test
    void verificationEmailCarriesTheActionLink() {
        PayUser user = AuthFixtures.user("ada@example.com", "hash");

        mail.sendVerification(user, "abc123");

        ArgumentCaptor<PayEmail> email = ArgumentCaptor.forClass(PayEmail.class);
        verify(sender).send(email.capture());
        assertThat(email.getValue().to()).isEqualTo("ada@example.com");
        assertThat(email.getValue().subject()).containsIgnoringCase("email");
        assertThat(email.getValue().textBody())
                .contains("https://app.example.com/pay/auth/verify?token=abc123")
                .doesNotContain("${");
    }

    @Test
    void passwordResetEmailCarriesTheActionLink() {
        PayUser user = AuthFixtures.user("ada@example.com", "hash");
        user.setName("Ada");

        mail.sendPasswordReset(user, "reset-tok");

        ArgumentCaptor<PayEmail> email = ArgumentCaptor.forClass(PayEmail.class);
        verify(sender).send(email.capture());
        assertThat(email.getValue().textBody())
                .contains("Hi Ada")
                .contains("https://app.example.com/pay/auth/password-reset/confirm?token=reset-tok");
    }

    @Test
    void aFailingSenderIsSwallowed() {
        doThrow(new RuntimeException("smtp down")).when(sender).send(any());

        assertThatCode(() -> mail.sendVerification(AuthFixtures.user("a@example.com", "h"), "t"))
                .doesNotThrowAnyException();
    }
}
