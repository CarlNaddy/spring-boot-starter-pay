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
package dev.payspring.auth;

import java.time.Duration;

/**
 * The auth tunables, passed to the services by whoever wires them —
 * {@code pay-auth-autoconfigure} builds this from {@code pay.auth.*}, but a
 * plain-Spring app can construct it directly. {@code pay-auth} deliberately has
 * no {@code @ConfigurationProperties} of its own.
 *
 * @param baseUrl                    absolute base for email action links, e.g. {@code https://app.example.com}
 * @param minPasswordLength          minimum password length (default 12)
 * @param requireEmailVerification   block password login until the email is verified
 * @param emailVerificationTtl       verification-token lifetime (default 24h)
 * @param passwordResetTtl           reset-token lifetime (default 30m)
 * @param resendCooldown             minimum gap between verification resends (default 60s)
 * @param lockoutMaxAttempts         consecutive bad-credential failures before a lock (default 5)
 * @param lockoutDuration            how long a locked account stays locked (default 15m)
 * @param postVerificationRedirect   where {@code GET /pay/auth/verify} redirects on success
 */
public record PayAuthSettings(
        String baseUrl,
        int minPasswordLength,
        boolean requireEmailVerification,
        Duration emailVerificationTtl,
        Duration passwordResetTtl,
        Duration resendCooldown,
        int lockoutMaxAttempts,
        Duration lockoutDuration,
        String postVerificationRedirect) {

    /** Library defaults with the given {@code baseUrl}. */
    public static PayAuthSettings withDefaults(String baseUrl) {
        return new PayAuthSettings(
                baseUrl,
                12,
                true,
                Duration.ofHours(24),
                Duration.ofMinutes(30),
                Duration.ofSeconds(60),
                5,
                Duration.ofMinutes(15),
                "/login?verified");
    }

    /** {@code baseUrl} without a trailing slash, joined with {@code path}. */
    public String link(String path) {
        String base = baseUrl == null ? "" : baseUrl.replaceAll("/+$", "");
        return base + path;
    }
}
