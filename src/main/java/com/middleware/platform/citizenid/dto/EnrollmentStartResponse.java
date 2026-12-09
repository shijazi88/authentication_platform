package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.UUID;

/** {@code enrollmentToken} is shown once; the app sends it as {@code X-Enrollment-Token} on every later step. */
public record EnrollmentStartResponse(UUID enrollmentId, String enrollmentToken, Instant expiresAt) {}
