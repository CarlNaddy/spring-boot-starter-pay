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
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.payspring.auth.AuthFixtures;
import dev.payspring.auth.PayAuthSettings;
import dev.payspring.auth.event.PayUserRegisteredEvent;
import dev.payspring.auth.exception.AuthExceptions.EmailAlreadyRegisteredException;
import dev.payspring.auth.exception.AuthExceptions.InvalidTokenException;
import dev.payspring.auth.exception.AuthExceptions.WeakPasswordException;
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayUserRepository;
import dev.payspring.auth.token.CommonPasswords;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

class PayRegistrationAndVerificationTest {

    private final PayUserRepository users = org.mockito.Mockito.mock(PayUserRepository.class);
    private final PasswordEncoder encoder = org.mockito.Mockito.mock(PasswordEncoder.class);
    private final ApplicationEventPublisher events = org.mockito.Mockito.mock(ApplicationEventPublisher.class);
    private final PayAuthMailService mail = org.mockito.Mockito.mock(PayAuthMailService.class);

    private final Clock clock = Clock.fixed(Instant.parse("2026-03-01T12:00:00Z"), ZoneOffset.UTC);
    private final PayAuthSettings settings = AuthFixtures.settings();
    private final PayPasswordPolicy policy = new PayPasswordPolicy(12, new CommonPasswords());

    private PayRegistrationService registration;
    private PayEmailVerificationService verification;

    @BeforeEach
    void setUp() {
        registration = new PayRegistrationService(users, policy, encoder, events);
        verification = new PayEmailVerificationService(users, mail, settings, clock);
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        when(encoder.encode(any())).thenReturn("bcrypt-hash");
    }

    @Test
    void registerCreatesUnverifiedUserAndPublishesEvent() {
        when(users.existsByEmailIgnoreCase("ada@example.com")).thenReturn(false);

        PayUser user = registration.register("ada@example.com", "a-strong-passphrase");

        assertThat(user.isEmailVerified()).isFalse();
        assertThat(user.getPasswordHash()).isEqualTo("bcrypt-hash");
        verify(events).publishEvent(any(PayUserRegisteredEvent.class));
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(users.existsByEmailIgnoreCase("ada@example.com")).thenReturn(true);

        assertThatExceptionOfType(EmailAlreadyRegisteredException.class)
                .isThrownBy(() -> registration.register("ada@example.com", "a-strong-passphrase"));
        verify(users, never()).save(any());
    }

    @Test
    void registerRejectsWeakPassword() {
        when(users.existsByEmailIgnoreCase(any())).thenReturn(false);

        assertThatExceptionOfType(WeakPasswordException.class)
                .isThrownBy(() -> registration.register("ada@example.com", "short"));
        verify(events, never()).publishEvent(any());
    }

    @Test
    void afterCommitListenerSendsTheFirstVerificationEmailForAnUnverifiedUser() {
        PayUser user = AuthFixtures.user("ada@example.com", "hash");
        when(users.findById(user.getId())).thenReturn(Optional.of(user));

        verification.onUserRegistered(new PayUserRegisteredEvent(this, user.getId(), user.getEmail()));

        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mail).sendVerification(org.mockito.ArgumentMatchers.eq(user), token.capture());
        assertThat(user.getEmailVerificationToken()).isEqualTo(token.getValue());
        assertThat(user.getEmailVerificationExpiresAt())
                .isEqualTo(clock.instant().plus(Duration.ofHours(24)));
    }

    @Test
    void afterCommitListenerSkipsAnAlreadyVerifiedUser() {
        PayUser user = AuthFixtures.user("g@example.com", null);
        user.setEmailVerified(true);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));

        verification.onUserRegistered(new PayUserRegisteredEvent(this, user.getId(), user.getEmail()));

        verify(mail, never()).sendVerification(any(), any());
    }

    @Test
    void verifyMarksTheAccountVerifiedAndClearsTheToken() {
        PayUser user = AuthFixtures.user("ada@example.com", "hash");
        user.startEmailVerification("tok-123", Duration.ofHours(24), clock.instant());
        when(users.findByEmailVerificationToken("tok-123")).thenReturn(Optional.of(user));

        verification.verify("tok-123");

        assertThat(user.isEmailVerified()).isTrue();
        assertThat(user.getEmailVerificationToken()).isNull();
    }

    @Test
    void verifyRejectsUnknownBlankAndExpiredTokens() {
        assertThatExceptionOfType(InvalidTokenException.class).isThrownBy(() -> verification.verify("  "));

        when(users.findByEmailVerificationToken("nope")).thenReturn(Optional.empty());
        assertThatExceptionOfType(InvalidTokenException.class).isThrownBy(() -> verification.verify("nope"));

        PayUser user = AuthFixtures.user("ada@example.com", "hash");
        user.startEmailVerification("stale", Duration.ofHours(24),
                clock.instant().minus(Duration.ofHours(25)));
        when(users.findByEmailVerificationToken("stale")).thenReturn(Optional.of(user));
        assertThatExceptionOfType(InvalidTokenException.class).isThrownBy(() -> verification.verify("stale"));
        assertThat(user.isEmailVerified()).isFalse();
    }

    @Test
    void resendRespectsTheCooldownAndNeverRevealsAccountExistence() {
        PayUser user = AuthFixtures.user("ada@example.com", "hash");
        user.startEmailVerification("t", Duration.ofHours(24), clock.instant().minusSeconds(30));
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));

        verification.resend("ada@example.com");   // within 60s cooldown → no send
        verify(mail, never()).sendVerification(any(), any());

        user.startEmailVerification("t", Duration.ofHours(24), clock.instant().minusSeconds(120));
        verification.resend("ada@example.com");   // cooldown elapsed → send
        verify(mail).sendVerification(any(), any());

        when(users.findByEmailIgnoreCase("ghost@example.com")).thenReturn(Optional.empty());
        verification.resend("ghost@example.com"); // no throw, no send
    }
}
