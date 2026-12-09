package com.middleware.platform.citizenid.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Enrollment limits for the Yemen ID app (docs/YEMEN_ID_DEVELOPER_SPEC.md §4.1).
 * Null values fall back to the defaults below.
 *
 * @param ttlMinutes                   how long an enrollment session stays open
 * @param maxDocumentAttempts          document scans allowed per enrollment
 * @param maxFingerprintAttemptsPerDay MOI fingerprint calls per national number in 24 h
 * @param maxStartsPerIpPerHour        enrollment starts per client IP per hour
 * @param maxStartsPerNumberPerDay     enrollment starts per national number per day
 * @param minNfiq2                     CID NFIQ 2 minimum (null = platform setting), calibrated in Phase 0
 * @param maxTamperScore               document tamper score sent to review above this (null = not checked
 *                                     until the SDK's scale is known)
 */
@ConfigurationProperties(prefix = "platform.cid.enrollment")
public record CidEnrollmentProperties(
        Integer ttlMinutes,
        Integer maxDocumentAttempts,
        Integer maxFingerprintAttemptsPerDay,
        Integer maxStartsPerIpPerHour,
        Integer maxStartsPerNumberPerDay,
        Integer minNfiq2,
        Integer maxTamperScore
) {
    public int ttlMinutesOrDefault() { return ttlMinutes == null ? 30 : ttlMinutes; }
    public int maxDocumentAttemptsOrDefault() { return maxDocumentAttempts == null ? 3 : maxDocumentAttempts; }
    public int maxFingerprintAttemptsPerDayOrDefault() {
        return maxFingerprintAttemptsPerDay == null ? 3 : maxFingerprintAttemptsPerDay;
    }
    public int maxStartsPerIpPerHourOrDefault() { return maxStartsPerIpPerHour == null ? 10 : maxStartsPerIpPerHour; }
    public int maxStartsPerNumberPerDayOrDefault() {
        return maxStartsPerNumberPerDay == null ? 5 : maxStartsPerNumberPerDay;
    }
}
