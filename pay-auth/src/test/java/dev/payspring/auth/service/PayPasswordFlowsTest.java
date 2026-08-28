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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.payspring.auth.AuthFixtures;
import dev.payspring.auth.exception.AuthExceptions.IncorrectPasswordException;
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
import org.springframework.security.crypto.password.PasswordEncoder;

class PayPasswordFlowsTest {

    private final PayUserRepository users = mock(PayUserRepository.class);
    private final PayAuthMailService mail = mock(PayAuthMailService.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-03-01T12:00:00Z"), ZoneOffset.UTC);
    private final PayPasswordPolicy policy = new PayPasswordPolicy(12, new CommonPasswords());

    private PayPasswordResetService reset;
    private PayAccountService account;

    @BeforeEach
    void setUp() {
        reset = new PayPasswordResetService(users, mail, policy, encoder, AuthFixtures.settings(), clock);
        account = new PayAccountService(users, policy, encoder);
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        when(encoder.encode(any())).thenReturn("new-hash");
    }

    @Test
    void requestForAnUnknownEmailIsSilent() {
        when(users.findByEmailIgnoreCase("ghost@example.com")).thenReturn(Optional.empty());

        reset.requestReset("ghost@example.com");

        verify(mail, never()).sendPasswordReset(any(), any());
    }

    @Test
    void requestForAKnownEmailIssuesAndEmailsAToken() {
        PayUser user = AuthFixtures.user("ada@example.com", "old");
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));

        reset.requestReset("ada@example.com");

        assertThat(user.getPasswordResetToken()).isNotBlank();
        assertThat(user.getPasswordResetExpiresAt()).isEqualTo(clock.instant().plus(Duration.ofMinutes(30)));
        verify(mail).sendPasswordReset(user, user.getPasswordResetToken());
    }

    @Test
    void resetIsSingleUseEnforcesExpiryStrengthAndClearsLock() {
        PayUser user = AuthFixtures.user("ada@example.com", "old");
        for (int i = 0; i < 5; i++) {
            user.registerFailedLogin(5, Duration.ofMinutes(15), clock.instant());
        }
        user.startPasswordReset("rtok", Duration.ofMinutes(30), clock.instant());
        // The mock keeps returning the same user; single-use is enforced because
        // completePasswordReset() nulls the expiry on the entity.
        when(users.findByPasswordResetToken("rtok")).thenReturn(Optional.of(user));

        assertThatExceptionOfType(WeakPasswordException.class)
                .isThrownBy(() -> reset.resetPassword("rtok", "short"));

        reset.resetPassword("rtok", "a-brand-new-strong-passphrase");
        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        assertThat(user.getLockedUntil()).isNull();
        assertThat(user.getFailedLoginAttempts()).isZero();

        assertThatExceptionOfType(InvalidTokenException.class)
                .isThrownBy(() -> reset.resetPassword("rtok", "a-brand-new-strong-passphrase"));
    }

    @Test
    void resetRejectsExpiredAndBlankTokens() {
        assertThatExceptionOfType(InvalidTokenException.class)
                .isThrownBy(() -> reset.resetPassword(" ", "a-brand-new-strong-passphrase"));

        PayUser user = AuthFixtures.user("ada@example.com", "old");
        user.startPasswordReset("stale", Duration.ofMinutes(30), clock.instant().minus(Duration.ofHours(1)));
        when(users.findByPasswordResetToken("stale")).thenReturn(Optional.of(user));
        assertThatExceptionOfType(InvalidTokenException.class)
                .isThrownBy(() -> reset.resetPassword("stale", "a-brand-new-strong-passphrase"));
    }

    @Test
    void changePasswordRequiresTheCorrectCurrentPasswordAndAStrongNewOne() {
        PayUser user = AuthFixtures.user("ada@example.com", "stored-hash");
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));
        when(encoder.matches("right", "stored-hash")).thenReturn(true);
        when(encoder.matches("wrong", "stored-hash")).thenReturn(false);

        assertThatExceptionOfType(IncorrectPasswordException.class)
                .isThrownBy(() -> account.changePassword("ada@example.com", "wrong", "a-strong-new-passphrase"));
        assertThatExceptionOfType(WeakPasswordException.class)
                .isThrownBy(() -> account.changePassword("ada@example.com", "right", "short"));

        account.changePassword("ada@example.com", "right", "a-strong-new-passphrase");
        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
    }

    @Test
    void currentAccountProjectsTheSafeFields() {
        PayUser user = AuthFixtures.user("ada@example.com", "hash");
        user.setName("Ada");
        user.setEmailVerified(true);
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));

        PayAccountService.AccountView view = account.currentAccount("ada@example.com");

        assertThat(view.email()).isEqualTo("ada@example.com");
        assertThat(view.name()).isEqualTo("Ada");
        assertThat(view.emailVerified()).isTrue();
        assertThat(view.roles()).containsExactly("USER");
    }
}
