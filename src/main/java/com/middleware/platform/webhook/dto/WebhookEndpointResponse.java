package com.middleware.platform.webhook.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** {@code secret} is present only when the endpoint is created or its secret rotated. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record WebhookEndpointResponse(UUID id, String url, List<String> events, boolean active, String createdBy,
                                      Instant createdAt, String secret) {}
