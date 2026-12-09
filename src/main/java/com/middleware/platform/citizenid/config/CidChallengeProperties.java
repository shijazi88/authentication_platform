package com.middleware.platform.citizenid.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Transaction confirmation limits (docs/YEMEN_ID_DEVELOPER_SPEC.md §4.4).
 *
 * @param ttlMinutes           how long a challenge waits for all its steps
 * @param maxBiometricAttempts fingerprint attempts in a BIOMETRIC step before it fails
 */
@ConfigurationProperties(prefix = "platform.cid.challenge")
public record CidChallengeProperties(Integer ttlMinutes, Integer maxBiometricAttempts) {
    public int ttlMinutesOrDefault() { return ttlMinutes == null ? 2 : ttlMinutes; }
    public int maxBiometricAttemptsOrDefault() { return maxBiometricAttempts == null ? 3 : maxBiometricAttempts; }
}
