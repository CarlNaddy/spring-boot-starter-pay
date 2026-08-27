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

import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Minimal user entity — analogous to what {@code devise} generates by default.
 * Deliberately not final/sealed: extend it if your app needs more fields, or
 * ignore it entirely and wire {@link dev.payspring.auth.service.PayUserDetailsService}
 * against your own entity via the {@link PayUserRepository} interface contract.
 */
@Entity
@Table(name = "pay_users", indexes = {
        @Index(name = "idx_pay_users_email", columnList = "email", unique = true)
})
public class PayUser {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, unique = true)
    private String email;

    /** Null for users who only ever authenticate via OAuth2. */
    private String passwordHash;

    private boolean emailVerified = false;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "pay_user_roles", joinColumns = @JoinColumn(name = "pay_user_id"))
    @Column(name = "role")
    private Set<String> roles = new HashSet<>(Set.of("USER"));

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected PayUser() {
        // JPA
    }

    public PayUser(String email, String passwordHash) {
        this.email = email;
        this.passwordHash = passwordHash;
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String hash) { this.passwordHash = hash; }
    public boolean isEmailVerified() { return emailVerified; }
    public void setEmailVerified(boolean verified) { this.emailVerified = verified; }
    public Set<String> getRoles() { return roles; }
    public Instant getCreatedAt() { return createdAt; }
}
