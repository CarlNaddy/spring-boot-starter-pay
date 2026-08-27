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

import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayUserRepository;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

/**
 * Standard username/password login path. Register this as the
 * {@code UserDetailsService} bean and wire {@code DaoAuthenticationProvider}
 * around it, or just rely on the auto-registered security config in
 * pay-auth-autoconfigure if you don't need anything custom.
 */
public class PayUserDetailsService implements UserDetailsService {

    private final PayUserRepository userRepository;

    public PayUserDetailsService(PayUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        PayUser user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException("No user with email " + email));

        if (user.getPasswordHash() == null) {
            // OAuth2-only account — password login must be rejected explicitly,
            // otherwise Spring Security would fail this with a confusing
            // "bad credentials" for an account that legitimately has no password.
            throw new UsernameNotFoundException(
                    "Account " + email + " has no password set; sign in with a linked provider instead.");
        }

        return User.builder()
                .username(user.getEmail())
                .password(user.getPasswordHash())
                .authorities(user.getRoles().stream().map(SimpleGrantedAuthority::new).toList())
                .accountLocked(false)
                .disabled(!user.isEmailVerified())
                .build();
    }
}
