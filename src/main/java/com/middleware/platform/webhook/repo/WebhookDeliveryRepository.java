package com.middleware.platform.webhook.repo;

import com.middleware.platform.webhook.domain.DeliveryStatus;
import com.middleware.platform.webhook.domain.WebhookDelivery;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WebhookDeliveryRepository extends JpaRepository<WebhookDelivery, UUID> {

    List<WebhookDelivery> findByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAt(DeliveryStatus status,
                                                                                    Instant now, Pageable page);

    List<WebhookDelivery> findByEndpointIdOrderByCreatedAtDesc(UUID endpointId, Pageable page);

    Optional<WebhookDelivery> findByIdAndTenantId(UUID id, UUID tenantId);
}
