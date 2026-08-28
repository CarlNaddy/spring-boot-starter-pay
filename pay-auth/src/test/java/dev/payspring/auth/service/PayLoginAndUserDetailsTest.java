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
import static org.mockito.Mockito.when;

import dev.payspring.auth.AuthFixtures;
import dev.payspring.auth.PayAuthSettings;
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayUserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

class PayLoginAndUserDetailsTest {

    private final PayUserRepository users = mock(PayUserRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-03-01T12:00:00Z"), ZoneOffset.UTC);

    private static Authentication auth(String name) {
        Authentication a = mock(Authentication.class);
        when(a.getName()).thenReturn(name);
        return a;
    }

    // --- lockout -------------------------------------------------------

    @Test
    void fifthFailureLocksAndSuccessClears() {
        PayLoginAttemptService lockout = new PayLoginAttemptService(users, AuthFixtures.settings(), clock);
        PayUser user = AuthFixtures.user("ada@example.com", "hash");
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));

        for (int i = 0; i < 5; i++) {
            lockout.onFailure(new AuthenticationFailureBadCredentialsEvent(
                    auth("ada@example.com"), new org.springframework.security.authentication.BadCredentialsException("x")));
        }
        assertThat(user.getLockedUntil()).isEqualTo(clock.instant().plus(Duration.ofMinutes(15)));

        lockout.onSuccess(new AuthenticationSuccessEvent(auth("ada@example.com")));
        assertThat(user.getLockedUntil()).isNull();
        assertThat(user.getFailedLoginAttempts()).isZero();
    }

    @Test
    void lockoutIgnoresUnknownAccounts() {
        PayLoginAttemptService lockout = new PayLoginAttemptService(users, AuthFixtures.settings(), clock);
        when(users.findByEmailIgnoreCase("ghost@example.com")).thenReturn(Optional.empty());

        lockout.onFailure(new AuthenticationFailureBadCredentialsEvent(auth("ghost@example.com"),
                new org.springframework.security.authentication.BadCredentialsException("x")));
        lockout.onSuccess(new AuthenticationSuccessEvent(auth("ghost@example.com")));
        // no exception, no save
    }

    // --- user details ----------------------------------------------

    private PayUserDetailsService uds(boolean requireVerification) {
        PayAuthSettings s = new PayAuthSettings("https://a", 12, requireVerification,
                Duration.ofHours(24), Duration.ofMinutes(30), Duration.ofSeconds(60), 5,
                Duration.ofMinutes(15), "/login");
        return new PayUserDetailsService(users, s, clock);
    }

    @Test
    void unknownUserAndPasswordlessAccountBothFail() {
        when(users.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());
        assertThatExceptionOfType(UsernameNotFoundException.class)
                .isThrownBy(() -> uds(true).loadUserByUsername("nobody@example.com"));

        PayUser oauthOnly = AuthFixtures.user("g@example.com", null);
        when(users.findByEmailIgnoreCase("g@example.com")).thenReturn(Optional.of(oauthOnly));
        assertThatExceptionOfType(UsernameNotFoundException.class)
                .isThrownBy(() -> uds(true).loadUserByUsername("g@example.com"))
                .withMessageContaining("linked provider");
    }

    @Test
    void lockedAndUnverifiedFlagsAreReflectedInUserDetails() {
        PayUser user = AuthFixtures.user("ada@example.com", "hash");
        user.getRoles().add("PAY_ADMIN");
        for (int i = 0; i < 5; i++) {
            user.registerFailedLogin(5, Duration.ofMinutes(15), clock.instant());
        }
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(user));

        UserDetails locked = uds(true).loadUserByUsername("ada@example.com");
        assertThat(locked.isAccountNonLocked()).isFalse();
        assertThat(locked.isEnabled()).isFalse(); // unverified + verification required
        assertThat(locked.getAuthorities()).extracting(Object::toString)
                .contains("ROLE_USER", "ROLE_PAY_ADMIN");

        user.clearLoginFailures();
        user.setEmailVerified(true);
        UserDetails ok = uds(true).loadUserByUsername("ada@example.com");
        assertThat(ok.isAccountNonLocked()).isTrue();
        assertThat(ok.isEnabled()).isTrue();

        user.setEmailVerified(false);
        assertThat(uds(false).loadUserByUsername("ada@example.com").isEnabled()).isTrue();
    }
}
