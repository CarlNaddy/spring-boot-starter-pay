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
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayUserRepository;
import java.time.Clock;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

/**
 * Builds Spring Security {@link UserDetails} from a {@link PayUser}. It only
 * <em>reads</em> state: {@code accountLocked} from {@code isLocked(now)},
 * {@code disabled} from {@code emailVerified} when
 * {@code pay.auth.require-email-verification} is on. Lockout counting lives in
 * {@link PayLoginAttemptService}.
 *
 * <p>An account with a {@code null} password hash (OAuth2-only) fails with a
 * message pointing the user at their linked provider — never "bad credentials".</p>
 */
public class PayUserDetailsService implements UserDetailsService {

    private final PayUserRepository users;
    private final PayAuthSettings settings;
    private final Clock clock;

    public PayUserDetailsService(PayUserRepository users, PayAuthSettings settings, Clock clock) {
        this.users = users;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        PayUser user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException("No account for that email"));
        if (user.getPasswordHash() == null) {
            throw new UsernameNotFoundException(
                    "This account has no password — sign in with your linked provider instead");
        }
        return User.builder()
                .username(user.getEmail())
                .password(user.getPasswordHash())
                .authorities(user.getRoles().stream()
                        .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                        .map(SimpleGrantedAuthority::new)
                        .toList())
                .accountLocked(user.isLocked(clock.instant()))
                .disabled(settings.requireEmailVerification() && !user.isEmailVerified())
                .build();
    }
}
