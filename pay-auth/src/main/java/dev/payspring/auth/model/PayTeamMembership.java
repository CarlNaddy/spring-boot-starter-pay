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
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/** A ({@link PayTeam}, {@link PayUser}) pair with a {@link TeamRole}; one row per user per team. */
@Entity
@Table(name = "pay_team_memberships", uniqueConstraints = {
        @UniqueConstraint(name = "uk_pay_team_membership", columnNames = {"pay_team_id", "pay_user_id"})
})
public class PayTeamMembership {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "pay_team_id", nullable = false)
    private PayTeam team;

    @ManyToOne(optional = false)
    @JoinColumn(name = "pay_user_id", nullable = false)
    private PayUser user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TeamRole role;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected PayTeamMembership() {
    }

    public PayTeamMembership(PayTeam team, PayUser user, TeamRole role) {
        this.team = team;
        this.user = user;
        this.role = role;
    }

    public UUID getId() {
        return id;
    }

    public PayTeam getTeam() {
        return team;
    }

    public PayUser getUser() {
        return user;
    }

    public TeamRole getRole() {
        return role;
    }

    public void setRole(TeamRole role) {
        this.role = role;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        return o instanceof PayTeamMembership other && id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return PayTeamMembership.class.hashCode();
    }
}
