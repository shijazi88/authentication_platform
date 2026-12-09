package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * {@code enrollmentToken} is shown once; the app sends it as {@code X-Enrollment-Token} on every later step.
 * {@code kind} is {@code ENROLLMENT} or {@code DEVICE_CHANGE} (this national number already has an active
 * Yemen ID, which moves to this phone when the steps complete).
 */
public record EnrollmentStartResponse(UUID enrollmentId, String enrollmentToken, Instant expiresAt, String kind) {}
