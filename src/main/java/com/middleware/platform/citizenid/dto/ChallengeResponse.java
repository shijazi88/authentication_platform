package com.middleware.platform.citizenid.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A challenge as the service provider sees it. Each step's {@code signature} is the
 * citizen's signed decision (PUSH, BIOMETRIC), kept as evidence.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChallengeResponse(
        UUID challengeId,
        String status,
        String actionType,
        String reference,
        String requestedMethod,
        boolean policyRaised,
        List<Step> steps,
        Instant expiresAt,
        Instant decidedAt
) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Step(int order, String method, String status, Instant decidedAt, String signature) {}
}
