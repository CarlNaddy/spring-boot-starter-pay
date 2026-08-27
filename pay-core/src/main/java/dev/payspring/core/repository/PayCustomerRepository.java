package dev.payspring.core.repository;

import dev.payspring.core.model.PayCustomer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PayCustomerRepository extends JpaRepository<PayCustomer, UUID> {

    Optional<PayCustomer> findByProcessorAndProcessorId(String processor, String processorId);

    Optional<PayCustomer> findByOwnerTypeAndOwnerIdAndProcessor(String ownerType, String ownerId, String processor);

    List<PayCustomer> findByOwnerTypeAndOwnerId(String ownerType, String ownerId);
}
