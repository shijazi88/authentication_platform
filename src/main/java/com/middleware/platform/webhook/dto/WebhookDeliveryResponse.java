package com.middleware.platform.webhook.dto;

import java.time.Instant;
import java.util.UUID;

public record WebhookDeliveryResponse(UUID id, UUID eventId, String eventType, String status, int attempts,
                                      Integer responseCode, String lastError, Instant nextRetryAt,
                                      Instant createdAt, Instant deliveredAt) {}
