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
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * Links a {@link PayUser} to an account on an external OAuth2/OIDC provider
 * (Google, GitHub, etc). A single user may have several — e.g. registered
 * with a password, later connected Google too.
 */
@Entity
@Table(name = "pay_oauth_identities", uniqueConstraints = {
        @UniqueConstraint(name = "uk_pay_oauth_provider_subject", columnNames = {"provider", "provider_user_id"})
})
public class PayOAuthIdentity {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "pay_user_id", nullable = false)
    private PayUser user;

    /** Registration id from Spring Security's ClientRegistrationRepository, e.g. "google". */
    @Column(nullable = false)
    private String provider;

    /** The stable subject/id from the provider (OIDC "sub", or provider-specific user id). */
    @Column(name = "provider_user_id", nullable = false)
    private String providerUserId;

    private String email;

    @Column(name = "linked_at", nullable = false)
    private Instant linkedAt = Instant.now();

    protected PayOAuthIdentity() {
        // JPA
    }

    public PayOAuthIdentity(PayUser user, String provider, String providerUserId, String email) {
        this.user = user;
        this.provider = provider;
        this.providerUserId = providerUserId;
        this.email = email;
    }

    public UUID getId() { return id; }
    public PayUser getUser() { return user; }
    public String getProvider() { return provider; }
    public String getProviderUserId() { return providerUserId; }
    public String getEmail() { return email; }
    public Instant getLinkedAt() { return linkedAt; }
}
