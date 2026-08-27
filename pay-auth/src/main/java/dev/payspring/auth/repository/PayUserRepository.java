package dev.payspring.auth.repository;

import dev.payspring.auth.model.PayUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PayUserRepository extends JpaRepository<PayUser, UUID> {
    Optional<PayUser> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
}
