package dev.payspring.auth.repository;

import dev.payspring.auth.model.PayOAuthIdentity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PayOAuthIdentityRepository extends JpaRepository<PayOAuthIdentity, UUID> {
    Optional<PayOAuthIdentity> findByProviderAndProviderUserId(String provider, String providerUserId);
}
