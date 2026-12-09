package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminCitizenDetail(AdminCitizenSummary citizen, List<Device> devices,
                                 List<AdminEnrollmentSummary> enrollments, List<Notification> notifications) {

    /** {@code hasPushToken}: false after the push service rejected the token, until the app sends a new one. */
    public record Device(UUID id, String platform, String pushProvider, boolean hasPushToken, String status,
                         Instant boundAt, Instant lastSeenAt) {}

    /** The last pushes to the citizen's phones, for "I did not get a notification" tickets. */
    public record Notification(String type, String provider, String status, int attempts, String lastError,
                               Instant createdAt, Instant sentAt) {}
}
