package com.middleware.platform.citizenid.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the service provider sees for a consent. {@code identity} is present for a
 * short window after approval; {@code authenticator.qrPayload} until the app claims
 * it or it expires.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ConsentResponse(
        UUID consentId,
        String status,
        String purpose,
        String reference,
        Instant expiresAt,
        Instant decidedAt,
        String rejectReason,
        String approvalMethod,
        Evidence evidence,
        List<String> fieldsReleased,
        Map<String, Object> identity,
        Authenticator authenticator
) {
    /** The citizen's signed decision, kept for disputes. */
    public record Evidence(String signature, UUID deviceId) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Authenticator(UUID bindingId, String status, String qrPayload, Instant qrExpiresAt) {}
}
