package com.middleware.platform.citizenid.dto;

/**
 * @param result        APPROVED (this step), REJECTED, NO_MATCH (fingerprint did not match; try again) or FAILED
 * @param status        the challenge's status after this answer
 * @param currentMethod the next step's method, or null when the challenge is finished
 * @param attemptsLeft  fingerprint attempts left in the current BIOMETRIC step
 */
public record ChallengeDecisionResponse(String result, String status, String currentMethod, int attemptsLeft) {}
