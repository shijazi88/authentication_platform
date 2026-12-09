package com.middleware.platform.citizenid.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Consent and authenticator limits (docs/YEMEN_ID_DEVELOPER_SPEC.md §4.2–§4.4).
 * Null values fall back to the defaults below.
 *
 * @param ttlMinutes             how long a consent waits for the citizen
 * @param identityWindowMinutes  how long the approved identity stays available to the provider
 * @param maxBiometricAttempts   fingerprint attempts per consent before it is rejected
 * @param bindingTokenMinutes    how long the QR binding token can be claimed
 * @param otpLockAfter           wrong codes in a row before the authenticator locks
 * @param otpLockMinutes         how long a lock lasts
 * @param otpRevokeAfter         wrong codes in a row before the authenticator is revoked
 */
@ConfigurationProperties(prefix = "platform.cid.consent")
public record CidConsentProperties(
        Integer ttlMinutes,
        Integer identityWindowMinutes,
        Integer maxBiometricAttempts,
        Integer bindingTokenMinutes,
        Integer otpLockAfter,
        Integer otpLockMinutes,
        Integer otpRevokeAfter
) {
    public int ttlMinutesOrDefault() { return ttlMinutes == null ? 10 : ttlMinutes; }
    public int identityWindowMinutesOrDefault() { return identityWindowMinutes == null ? 15 : identityWindowMinutes; }
    public int maxBiometricAttemptsOrDefault() { return maxBiometricAttempts == null ? 3 : maxBiometricAttempts; }
    public int bindingTokenMinutesOrDefault() { return bindingTokenMinutes == null ? 5 : bindingTokenMinutes; }
    public int otpLockAfterOrDefault() { return otpLockAfter == null ? 5 : otpLockAfter; }
    public int otpLockMinutesOrDefault() { return otpLockMinutes == null ? 15 : otpLockMinutes; }
    public int otpRevokeAfterOrDefault() { return otpRevokeAfter == null ? 10 : otpRevokeAfter; }
}
