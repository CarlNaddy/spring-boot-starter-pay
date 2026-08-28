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
package dev.payspring.auth.autoconfigure;

import dev.payspring.auth.PayAuthSettings;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * Everything under {@code pay.auth.*}. {@link #toSettings()} projects these into
 * the {@link PayAuthSettings} the {@code pay-auth} services consume.
 */
@ConfigurationProperties(prefix = "pay.auth")
public class PayAuthProperties {

    /** Register the default {@code SecurityFilterChain}. Set false to supply your own. */
    private boolean autoSecurityConfig = true;

    /** Paths always permitted without authentication, in addition to the built-in auth endpoints. */
    private List<String> publicPaths = List.of("/login/**", "/oauth2/**", "/error");

    /** Block password login until the email is verified. */
    private boolean requireEmailVerification = true;

    /** Absolute base URL used to build email action links. */
    private String baseUrl = "http://localhost:8080";

    /** Minimum password length. */
    private int minPasswordLength = 12;

    /** Where {@code GET /pay/auth/verify} redirects after a successful verification. */
    private String postVerificationRedirect = "/";

    /** Verification-token lifetime. */
    private Duration emailVerificationTokenTtl = Duration.ofHours(24);

    /** Password-reset-token lifetime. */
    private Duration passwordResetTokenTtl = Duration.ofMinutes(30);

    /** Minimum gap between verification-email resends for one account. */
    private Duration resendCooldown = Duration.ofSeconds(60);

    @NestedConfigurationProperty
    private final Lockout lockout = new Lockout();

    public PayAuthSettings toSettings() {
        return new PayAuthSettings(baseUrl, minPasswordLength, requireEmailVerification,
                emailVerificationTokenTtl, passwordResetTokenTtl, resendCooldown,
                lockout.getMaxAttempts(), lockout.getLockoutDuration(), postVerificationRedirect);
    }

    /** Account-lockout tuning. */
    public static class Lockout {
        /** Consecutive bad-credential failures before the account locks. */
        private int maxAttempts = 5;
        /** How long a locked account stays locked. */
        private Duration lockoutDuration = Duration.ofMinutes(15);

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public Duration getLockoutDuration() {
            return lockoutDuration;
        }

        public void setLockoutDuration(Duration lockoutDuration) {
            this.lockoutDuration = lockoutDuration;
        }
    }

    public boolean isAutoSecurityConfig() {
        return autoSecurityConfig;
    }

    public void setAutoSecurityConfig(boolean autoSecurityConfig) {
        this.autoSecurityConfig = autoSecurityConfig;
    }

    public List<String> getPublicPaths() {
        return publicPaths;
    }

    public void setPublicPaths(List<String> publicPaths) {
        this.publicPaths = publicPaths;
    }

    public boolean isRequireEmailVerification() {
        return requireEmailVerification;
    }

    public void setRequireEmailVerification(boolean requireEmailVerification) {
        this.requireEmailVerification = requireEmailVerification;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public int getMinPasswordLength() {
        return minPasswordLength;
    }

    public void setMinPasswordLength(int minPasswordLength) {
        this.minPasswordLength = minPasswordLength;
    }

    public String getPostVerificationRedirect() {
        return postVerificationRedirect;
    }

    public void setPostVerificationRedirect(String postVerificationRedirect) {
        this.postVerificationRedirect = postVerificationRedirect;
    }

    public Duration getEmailVerificationTokenTtl() {
        return emailVerificationTokenTtl;
    }

    public void setEmailVerificationTokenTtl(Duration emailVerificationTokenTtl) {
        this.emailVerificationTokenTtl = emailVerificationTokenTtl;
    }

    public Duration getPasswordResetTokenTtl() {
        return passwordResetTokenTtl;
    }

    public void setPasswordResetTokenTtl(Duration passwordResetTokenTtl) {
        this.passwordResetTokenTtl = passwordResetTokenTtl;
    }

    public Duration getResendCooldown() {
        return resendCooldown;
    }

    public void setResendCooldown(Duration resendCooldown) {
        this.resendCooldown = resendCooldown;
    }

    public Lockout getLockout() {
        return lockout;
    }
}
