package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What waits for the citizen's answer in the app. */
public record InboxResponse(List<ConsentItem> consents, List<ChallengeItem> challenges) {

    public record ConsentItem(UUID consentId, String providerName, String purpose, Instant expiresAt) {}

    /** {@code currentMethod} tells the app what to do: PUSH or BIOMETRIC; OTP means a code given to the provider. */
    public record ChallengeItem(UUID challengeId, String providerName, String actionType, String currentMethod,
                                Instant expiresAt) {}
}
