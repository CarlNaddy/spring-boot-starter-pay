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

import dev.payspring.auth.PayAuthSettings;
import dev.payspring.auth.exception.AuthExceptions.InvalidTokenException;
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayUserRepository;
import dev.payspring.auth.token.SecureTokens;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Single-use, time-limited password-reset tokens with no user enumeration:
 * {@link #requestReset(String)} always returns normally (an email goes out only
 * if the account exists); {@link #resetPassword(String, String)} validates the
 * token, enforces the password policy, sets the new hash, consumes the token, and
 * clears any account lock.
 */
public class PayPasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PayPasswordResetService.class);

    private final PayUserRepository users;
    private final PayAuthMailService mail;
    private final PayPasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final PayAuthSettings settings;
    private final Clock clock;

    public PayPasswordResetService(PayUserRepository users, PayAuthMailService mail,
            PayPasswordPolicy passwordPolicy, PasswordEncoder passwordEncoder,
            PayAuthSettings settings, Clock clock) {
        this.users = users;
        this.mail = mail;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.settings = settings;
        this.clock = clock;
    }

    @Transactional
    public void requestReset(String email) {
        users.findByEmailIgnoreCase(email).ifPresentOrElse(user -> {
            String token = SecureTokens.urlSafe();
            user.startPasswordReset(token, settings.passwordResetTtl(), now());
            users.save(user);
            mail.sendPasswordReset(user, token);
        }, () -> log.debug("Password-reset requested for unknown address — no email sent"));
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        if (token == null || token.isBlank()) {
            throw new InvalidTokenException();
        }
        PayUser user = users.findByPasswordResetToken(token).orElseThrow(InvalidTokenException::new);
        if (user.passwordResetExpired(now())) {
            throw new InvalidTokenException();
        }
        passwordPolicy.check(newPassword);
        user.completePasswordReset(passwordEncoder.encode(newPassword));
        users.save(user);
        log.debug("Password reset completed for user {}", user.getId());
    }

    private Instant now() {
        return clock.instant();
    }
}
