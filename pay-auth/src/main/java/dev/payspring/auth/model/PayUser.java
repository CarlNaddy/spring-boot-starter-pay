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

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * A local user account. Holds everything the session-based auth flows need:
 * the password hash (nullable — OAuth2-only accounts have none), verification
 * state, single-use verification / password-reset tokens with their expiries,
 * and the failed-login / lockout counters.
 *
 * <p><strong>Tokens are stored in plaintext in v1.</strong> They are 256-bit
 * url-safe random strings, single-use (cleared on consumption) and short-lived
 * (verification 24h, reset 30m). Hashing at rest is a v1.1 hardening; the column
 * layout does not change when it lands.</p>
 */
@Entity
@Table(name = "pay_users", indexes = {
        @Index(name = "idx_pay_users_email", columnList = "email", unique = true),
        @Index(name = "idx_pay_users_email_verification_token", columnList = "email_verification_token"),
        @Index(name = "idx_pay_users_password_reset_token", columnList = "password_reset_token")
})
public class PayUser {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    /** Login identity; unique, matched case-insensitively by the repository. */
    @Column(nullable = false, unique = true)
    private String email;

    /** Display name, optional. */
    private String name;

    /** bcrypt hash, or {@code null} for an account that only signs in via a linked provider. */
    @Column(name = "password_hash")
    private String passwordHash;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified = false;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts = 0;

    /** Last recorded bad-credentials failure; used to expire the failure window. */
    @Column(name = "last_failed_login_at")
    private Instant lastFailedLoginAt;

    /** Non-null and in the future while the account is locked. */
    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "email_verification_token")
    private String emailVerificationToken;

    @Column(name = "email_verification_expires_at")
    private Instant emailVerificationExpiresAt;

    /** When the last verification email was sent; backs the resend rate limit. */
    @Column(name = "email_verification_sent_at")
    private Instant emailVerificationSentAt;

    @Column(name = "password_reset_token")
    private String passwordResetToken;

    @Column(name = "password_reset_expires_at")
    private Instant passwordResetExpiresAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "pay_user_roles", joinColumns = @JoinColumn(name = "pay_user_id"))
    @Column(name = "role")
    private Set<String> roles = new HashSet<>(Set.of("USER"));

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected PayUser() {
    }

    public PayUser(String email, String passwordHash) {
        this.email = email;
        this.passwordHash = passwordHash;
    }

    // --- lockout ---------------------------------------------------------

    /** {@code true} while {@link #lockedUntil} is set and still in the future at {@code now}. */
    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    /**
     * Record a bad-credentials failure. The counter resets first if the previous
     * failure is older than {@code window}. Once it reaches {@code maxAttempts}
     * the account is locked for {@code lockoutDuration}.
     */
    public void registerFailedLogin(int maxAttempts, Duration lockoutDuration, Instant now) {
        if (lastFailedLoginAt != null && lastFailedLoginAt.plus(lockoutDuration).isBefore(now)) {
            failedLoginAttempts = 0;
        }
        failedLoginAttempts++;
        lastFailedLoginAt = now;
        if (failedLoginAttempts >= maxAttempts) {
            lockedUntil = now.plus(lockoutDuration);
        }
    }

    /** Clear the failure counters and any lock (called on a successful login or a reset). */
    public void clearLoginFailures() {
        failedLoginAttempts = 0;
        lastFailedLoginAt = null;
        lockedUntil = null;
    }

    // --- email verification --------------------------------------------

    public void startEmailVerification(String token, Duration ttl, Instant now) {
        this.emailVerificationToken = token;
        this.emailVerificationExpiresAt = now.plus(ttl);
        this.emailVerificationSentAt = now;
    }

    public boolean emailVerificationExpired(Instant now) {
        return emailVerificationExpiresAt == null || emailVerificationExpiresAt.isBefore(now);
    }

    /** Can a verification email be resent — i.e. is the account still unverified and past the cooldown? */
    public boolean canResendVerification(Duration cooldown, Instant now) {
        return !emailVerified
                && (emailVerificationSentAt == null || emailVerificationSentAt.plus(cooldown).isBefore(now));
    }

    public void completeEmailVerification() {
        this.emailVerified = true;
        this.emailVerificationToken = null;
        this.emailVerificationExpiresAt = null;
    }

    // --- password reset ---------------------------------------------

    public void startPasswordReset(String token, Duration ttl, Instant now) {
        this.passwordResetToken = token;
        this.passwordResetExpiresAt = now.plus(ttl);
    }

    public boolean passwordResetExpired(Instant now) {
        return passwordResetExpiresAt == null || passwordResetExpiresAt.isBefore(now);
    }

    /** Set the new hash, consume the reset token, and clear any lock. */
    public void completePasswordReset(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        this.passwordResetToken = null;
        this.passwordResetExpiresAt = null;
        clearLoginFailures();
    }

    // --- accessors ------------------------------------------------

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public int getFailedLoginAttempts() {
        return failedLoginAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public String getEmailVerificationToken() {
        return emailVerificationToken;
    }

    public Instant getEmailVerificationExpiresAt() {
        return emailVerificationExpiresAt;
    }

    public String getPasswordResetToken() {
        return passwordResetToken;
    }

    public Instant getPasswordResetExpiresAt() {
        return passwordResetExpiresAt;
    }

    public Set<String> getRoles() {
        return roles;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        return o instanceof PayUser other && id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return PayUser.class.hashCode();
    }
}
