package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Who has a Yemen ID relationship with whom: consents, authenticators and confirmations
 * between service providers and citizens (spec §5.6). National numbers are masked.
 * For a provider's own view, {@code providerId} and {@code citizenId} are left out: the
 * internal citizen id is the same for every provider and would let them link customers.
 */
public final class CidRelations {

    public record ConsentRow(UUID id, UUID providerId, String providerCode, String providerName, UUID citizenId,
                             String maskedNationalNumber, String purpose, String status, String reference,
                             String rejectReason, Instant createdAt, Instant decidedAt) {
        public ConsentRow forProvider() {
            return new ConsentRow(id, null, providerCode, providerName, null, maskedNationalNumber, purpose, status,
                    reference, rejectReason, createdAt, decidedAt);
        }
    }

    /** {@code used}: at least one code was accepted. */
    public record AuthenticatorRow(UUID id, UUID providerId, String providerCode, String providerName, UUID citizenId,
                                   String maskedNationalNumber, UUID consentId, String status, boolean used,
                                   Instant lockedUntil, Instant createdAt, Instant claimedAt) {
        public AuthenticatorRow forProvider() {
            return new AuthenticatorRow(id, null, providerCode, providerName, null, maskedNationalNumber, consentId,
                    status, used, lockedUntil, createdAt, claimedAt);
        }
    }

    public record Step(String method, String status) {}

    public record ChallengeRow(UUID id, UUID providerId, String providerCode, String providerName, UUID citizenId,
                               String maskedNationalNumber, String actionType, String status, String reference,
                               List<Step> steps, Instant createdAt, Instant decidedAt) {
        public ChallengeRow forProvider() {
            return new ChallengeRow(id, null, providerCode, providerName, null, maskedNationalNumber, actionType,
                    status, reference, steps, createdAt, decidedAt);
        }
    }

    /**
     * One provider's totals. Declined consents = rejected, expired or cancelled; authenticators =
     * claimed, active or locked; other confirmations = rejected, failed, expired or cancelled.
     */
    public record ProviderCounts(long consentsApproved, long consentsPending, long consentsDeclined,
                                 long authenticators, long confirmationsApproved, long confirmationsPending,
                                 long confirmationsOther) {}

    private CidRelations() {}

    /** One fingerprint check (V35) for support: quality figures and MOI's answer; never the image. */
    public record FingerprintCheckRow(UUID id, Instant createdAt, String flow, UUID flowId, UUID citizenId,
                                      String maskedNationalNumber, UUID providerId, String providerCode,
                                      String providerName, Integer fingerPosition, boolean demo, String imageFormat,
                                      Integer imageWidth, Integer imageHeight, Integer imageBytes, Integer ppi,
                                      Double wsqRatio, Integer nfiq2, String qualityStatus, String qualityMessage,
                                      String outcome, Integer errorCode, String errorMessage, UUID moiRequestId,
                                      Long moiDurationMs) {}
}
