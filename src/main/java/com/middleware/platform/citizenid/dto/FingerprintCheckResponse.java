package com.middleware.platform.citizenid.dto;

/**
 * @param result       MATCH or NO_MATCH
 * @param status       the enrollment's status after this step
 * @param attemptsLeft fingerprint attempts left today for this national number
 */
public record FingerprintCheckResponse(String result, String status, int attemptsLeft) {}
