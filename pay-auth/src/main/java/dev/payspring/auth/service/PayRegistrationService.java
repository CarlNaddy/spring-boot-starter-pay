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

import dev.payspring.auth.event.PayUserRegisteredEvent;
import dev.payspring.auth.exception.AuthExceptions.EmailAlreadyRegisteredException;
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayUserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates an unverified {@link PayUser} from an email + password. Rejects a
 * duplicate email ({@code 409}) and a password that fails {@link PayPasswordPolicy}
 * ({@code 422}). On success it publishes {@link PayUserRegisteredEvent}; the
 * first verification email is sent by {@code PayEmailVerificationService}'s
 * after-commit listener on that event.
 */
public class PayRegistrationService {

    private final PayUserRepository users;
    private final PayPasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;

    public PayRegistrationService(PayUserRepository users, PayPasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder, ApplicationEventPublisher events) {
        this.users = users;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
    }

    @Transactional
    public PayUser register(String email, String rawPassword) {
        if (users.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyRegisteredException();
        }
        passwordPolicy.check(rawPassword);
        PayUser user = users.save(new PayUser(email, passwordEncoder.encode(rawPassword)));
        events.publishEvent(new PayUserRegisteredEvent(this, user.getId(), user.getEmail()));
        return user;
    }
}
