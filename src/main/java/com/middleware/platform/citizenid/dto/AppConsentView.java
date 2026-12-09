package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A consent as the citizen sees it. The app signs {@code displayHash} with its
 * decision ("what you see is what you sign").
 */
public record AppConsentView(UUID consentId, String providerName, String purpose, List<String> requestedFields,
                             String status, Instant expiresAt, String displayHash, int attemptsLeft) {}
