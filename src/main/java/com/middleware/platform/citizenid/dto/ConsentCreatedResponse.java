package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.UUID;

public record ConsentCreatedResponse(UUID consentId, String status, Instant expiresAt) {}
