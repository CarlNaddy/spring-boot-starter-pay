package dev.payspring.core.repository;

import dev.payspring.core.model.PayCharge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PayChargeRepository extends JpaRepository<PayCharge, UUID> {

    Optional<PayCharge> findByProcessorId(String processorId);
}
