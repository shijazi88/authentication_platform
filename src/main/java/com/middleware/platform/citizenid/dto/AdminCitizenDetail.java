package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminCitizenDetail(AdminCitizenSummary citizen, List<Device> devices,
                                 List<AdminEnrollmentSummary> enrollments) {

    public record Device(UUID id, String platform, String pushProvider, String status, Instant boundAt,
                         Instant lastSeenAt) {}
}
