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

import dev.payspring.auth.exception.AuthExceptions.IncorrectPasswordException;
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayUserRepository;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read + change operations for the signed-in user: the {@code /pay/auth/me}
 * projection and {@code change-password} (re-checks the current password, applies
 * {@link PayPasswordPolicy}).
 */
public class PayAccountService {

    private final PayUserRepository users;
    private final PayPasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;

    public PayAccountService(PayUserRepository users, PayPasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
    }

    /** The {@code GET /pay/auth/me} body. */
    public record AccountView(String email, String name, boolean emailVerified, Set<String> roles) {
    }

    @Transactional(readOnly = true)
    public AccountView currentAccount(String email) {
        PayUser user = load(email);
        return new AccountView(user.getEmail(), user.getName(), user.isEmailVerified(),
                new TreeSet<>(user.getRoles()));
    }

    @Transactional
    public void changePassword(String email, String currentPassword, String newPassword) {
        PayUser user = load(email);
        if (user.getPasswordHash() == null
                || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new IncorrectPasswordException();
        }
        passwordPolicy.check(newPassword);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        users.save(user);
    }

    private PayUser load(String email) {
        return users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException("No account for that email"));
    }
}
