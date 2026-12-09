package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A challenge as the citizen sees it: who asks, what for, and which step is next.
 * The app signs {@code displayHash} and {@code currentMethod} with its decision.
 */
public record AppChallengeView(UUID challengeId, String providerName, String actionType, Map<String, String> display,
                               List<ChallengeResponse.Step> steps, String currentMethod, String status,
                               Instant expiresAt, String displayHash, int attemptsLeft) {}
