package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.UUID;

/** A citizen as support sees it: the national number is masked (last 4 digits). */
public record AdminCitizenSummary(UUID id, String maskedNationalNumber, String status, String enrollmentLevel,
                                  String devicePlatform, Instant deviceLastSeenAt, Instant enrolledAt,
                                  Instant createdAt) {}
