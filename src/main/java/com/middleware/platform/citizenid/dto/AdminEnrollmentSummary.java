package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminEnrollmentSummary(UUID id, UUID citizenId, String maskedNationalNumber, String status,
                                     String failureReason, int documentAttempts, int fingerprintAttempts,
                                     Instant createdAt, Instant completedAt) {}
