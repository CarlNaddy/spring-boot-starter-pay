package dev.payspring.core.repository;

import dev.payspring.core.model.PaySubscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaySubscriptionRepository extends JpaRepository<PaySubscription, UUID> {

    Optional<PaySubscription> findByProcessorId(String processorId);

    List<PaySubscription> findByCustomer_OwnerTypeAndCustomer_OwnerId(String ownerType, String ownerId);
}
