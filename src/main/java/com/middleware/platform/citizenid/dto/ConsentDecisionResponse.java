package com.middleware.platform.citizenid.dto;

/**
 * @param result       APPROVED, REJECTED or NO_MATCH (fingerprint did not match; try again)
 * @param status       the consent's status after this answer
 * @param attemptsLeft fingerprint attempts left for this consent
 */
public record ConsentDecisionResponse(String result, String status, int attemptsLeft) {}
