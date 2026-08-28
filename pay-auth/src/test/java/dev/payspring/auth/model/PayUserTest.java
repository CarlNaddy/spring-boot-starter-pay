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
package dev.payspring.auth.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PayUserTest {

    private static final Duration LOCK = Duration.ofMinutes(15);

    @Test
    void locksOnTheFifthConsecutiveFailureAndClearsOnSuccess() {
        PayUser user = new PayUser("a@example.com", "hash");
        Instant t = Instant.parse("2026-01-01T00:00:00Z");

        for (int i = 0; i < 4; i++) {
            user.registerFailedLogin(5, LOCK, t.plusSeconds(i));
            assertThat(user.isLocked(t.plusSeconds(i))).isFalse();
        }
        user.registerFailedLogin(5, LOCK, t.plusSeconds(4));

        assertThat(user.getFailedLoginAttempts()).isEqualTo(5);
        assertThat(user.isLocked(t.plusSeconds(4))).isTrue();
        assertThat(user.isLocked(t.plus(LOCK).plusSeconds(10))).isFalse();

        user.clearLoginFailures();
        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    void failureCounterResetsWhenTheLastFailureIsOutsideTheWindow() {
        PayUser user = new PayUser("a@example.com", "hash");
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        user.registerFailedLogin(5, LOCK, t);
        user.registerFailedLogin(5, LOCK, t.plusSeconds(30));
        assertThat(user.getFailedLoginAttempts()).isEqualTo(2);

        // Next failure is well past the window measured from the last one → counter resets.
        user.registerFailedLogin(5, LOCK, t.plusSeconds(30).plus(LOCK).plusSeconds(1));
        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
    }

    @Test
    void emailVerificationLifecycle() {
        PayUser user = new PayUser("a@example.com", "hash");
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        user.startEmailVerification("tok", Duration.ofHours(24), now);
        assertThat(user.getEmailVerificationToken()).isEqualTo("tok");
        assertThat(user.emailVerificationExpired(now.plus(Duration.ofHours(1)))).isFalse();
        assertThat(user.emailVerificationExpired(now.plus(Duration.ofHours(25)))).isTrue();
        assertThat(user.canResendVerification(Duration.ofSeconds(60), now.plusSeconds(30))).isFalse();
        assertThat(user.canResendVerification(Duration.ofSeconds(60), now.plusSeconds(61))).isTrue();

        user.completeEmailVerification();
        assertThat(user.isEmailVerified()).isTrue();
        assertThat(user.getEmailVerificationToken()).isNull();
        assertThat(user.canResendVerification(Duration.ofSeconds(60), now.plusSeconds(9999))).isFalse();
    }

    @Test
    void passwordResetLifecycleClearsLock() {
        PayUser user = new PayUser("a@example.com", "old");
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        user.registerFailedLogin(5, LOCK, now);

        user.startPasswordReset("rtok", Duration.ofMinutes(30), now);
        assertThat(user.passwordResetExpired(now.plus(Duration.ofMinutes(10)))).isFalse();
        assertThat(user.passwordResetExpired(now.plus(Duration.ofMinutes(31)))).isTrue();

        user.completePasswordReset("new");
        assertThat(user.getPasswordHash()).isEqualTo("new");
        assertThat(user.getPasswordResetToken()).isNull();
        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLockedUntil()).isNull();
    }
}
