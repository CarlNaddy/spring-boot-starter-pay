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

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * A multi-tenant billing owner. Ships so a {@code PayCustomer} with
 * {@code ownerType == "PayTeam"} resolves out of the box; no auth flow creates or
 * requires a team.
 */
@Entity
@Table(name = "pay_teams")
public class PayTeam {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(nullable = false)
    private String name;

    /** The user who owns the team (billing responsible). */
    @ManyToOne(optional = false)
    @JoinColumn(name = "owner_user_id", nullable = false)
    private PayUser ownerUser;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected PayTeam() {
    }

    public PayTeam(String name, PayUser ownerUser) {
        this.name = name;
        this.ownerUser = ownerUser;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public PayUser getOwnerUser() {
        return ownerUser;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        return o instanceof PayTeam other && id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return PayTeam.class.hashCode();
    }
}
