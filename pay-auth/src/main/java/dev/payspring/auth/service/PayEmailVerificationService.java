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
import dev.payspring.auth.event.PayUserRegisteredEvent;
import dev.payspring.auth.exception.AuthExceptions.InvalidTokenException;
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayUserRepository;
import dev.payspring.auth.token.SecureTokens;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Issues and consumes single-use, time-limited email-verification tokens.
 *
 * <ul>
 *   <li>{@link #start(PayUser)} — set a fresh token + expiry and send the email.</li>
 *   <li>{@link #verify(String)} — mark verified, clear the token; {@code 400} on a
 *       missing or expired token.</li>
 *   <li>{@link #resend(String)} — regenerate and resend once per
 *       {@code resendCooldown}; always returns void so it reveals nothing about
 *       whether the account exists.</li>
 * </ul>
 *
 * <p>Registration triggers the first email via a {@code @TransactionalEventListener}
 * on {@link PayUserRegisteredEvent} that fires <em>after</em> the registration
 * transaction commits.</p>
 */
public class PayEmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(PayEmailVerificationService.class);

    private final PayUserRepository users;
    private final PayAuthMailService mail;
    private final PayAuthSettings settings;
    private final Clock clock;

    public PayEmailVerificationService(PayUserRepository users, PayAuthMailService mail,
            PayAuthSettings settings, Clock clock) {
        this.users = users;
        this.mail = mail;
        this.settings = settings;
        this.clock = clock;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onUserRegistered(PayUserRegisteredEvent event) {
        users.findById(event.userId()).ifPresent(user -> {
            if (!user.isEmailVerified()) {
                start(user);
            }
        });
    }

    @Transactional
    public void start(PayUser user) {
        String token = SecureTokens.urlSafe();
        user.startEmailVerification(token, settings.emailVerificationTtl(), now());
        users.save(user);
        mail.sendVerification(user, token);
    }

    @Transactional
    public void verify(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidTokenException();
        }
        PayUser user = users.findByEmailVerificationToken(token).orElseThrow(InvalidTokenException::new);
        if (user.emailVerificationExpired(now())) {
            throw new InvalidTokenException();
        }
        user.completeEmailVerification();
        users.save(user);
        log.debug("Email verified for user {}", user.getId());
    }

    @Transactional
    public void resend(String email) {
        users.findByEmailIgnoreCase(email).ifPresent(user -> {
            if (user.canResendVerification(settings.resendCooldown(), now())) {
                start(user);
            } else {
                log.debug("Verification resend for {} suppressed (cooldown or already verified)", user.getId());
            }
        });
    }

    private Instant now() {
        return clock.instant();
    }
}
