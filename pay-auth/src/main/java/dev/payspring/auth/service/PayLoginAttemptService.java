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
import dev.payspring.auth.repository.PayUserRepository;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.transaction.annotation.Transactional;

/**
 * Drives account lockout from Spring Security's authentication events, keeping the
 * counting out of {@link PayUserDetailsService} (which only <em>reads</em>
 * {@code lockedUntil}). After {@code lockoutMaxAttempts} consecutive
 * bad-credential failures the account is locked for {@code lockoutDuration}; the
 * next successful authentication clears the counters and the lock.
 *
 * <p>Requires the security setup to publish authentication events (the default
 * {@code AuthenticationEventPublisher} does).</p>
 */
public class PayLoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(PayLoginAttemptService.class);

    private final PayUserRepository users;
    private final PayAuthSettings settings;
    private final Clock clock;

    public PayLoginAttemptService(PayUserRepository users, PayAuthSettings settings, Clock clock) {
        this.users = users;
        this.settings = settings;
        this.clock = clock;
    }

    @EventListener
    @Transactional
    public void onFailure(AbstractAuthenticationFailureEvent event) {
        String email = String.valueOf(event.getAuthentication().getName());
        users.findByEmailIgnoreCase(email).ifPresent(user -> {
            user.registerFailedLogin(settings.lockoutMaxAttempts(), settings.lockoutDuration(), clock.instant());
            users.save(user);
            if (user.isLocked(clock.instant())) {
                log.info("Account {} locked until {} after {} failed attempts",
                        user.getId(), user.getLockedUntil(), user.getFailedLoginAttempts());
            }
        });
    }

    @EventListener
    @Transactional
    public void onSuccess(AuthenticationSuccessEvent event) {
        String email = String.valueOf(event.getAuthentication().getName());
        users.findByEmailIgnoreCase(email).ifPresent(user -> {
            if (user.getFailedLoginAttempts() > 0 || user.getLockedUntil() != null) {
                user.clearLoginFailures();
                users.save(user);
            }
        });
    }
}
