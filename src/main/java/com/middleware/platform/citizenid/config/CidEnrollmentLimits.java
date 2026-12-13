package com.middleware.platform.citizenid.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Admin-editable Yemen ID enrollment limits (Settings → Yemen ID). Stored under platform
 * setting {@link #KEY}; until someone saves them the server configuration
 * ({@link CidEnrollmentProperties}) applies. Changes take effect within seconds, no redeploy.
 *
 * @param maxFingerprintAttemptsPerDay fingerprint checks sent to the registry per national number in 24 h
 * @param maxStartsPerNumberPerDay     enrollments started per national number per day
 * @param maxStartsPerIpPerHour        enrollments started per client IP per hour
 * @param maxDocumentAttempts          ID card scans allowed per enrollment
 */
public record CidEnrollmentLimits(
        @Min(1) @Max(100) int maxFingerprintAttemptsPerDay,
        @Min(1) @Max(1000) int maxStartsPerNumberPerDay,
        @Min(1) @Max(10_000) int maxStartsPerIpPerHour,
        @Min(1) @Max(20) int maxDocumentAttempts
) {
    public static final String KEY = "CID_ENROLLMENT_LIMITS";

    public static CidEnrollmentLimits from(CidEnrollmentProperties p) {
        return new CidEnrollmentLimits(p.maxFingerprintAttemptsPerDayOrDefault(), p.maxStartsPerNumberPerDayOrDefault(),
                p.maxStartsPerIpPerHourOrDefault(), p.maxDocumentAttemptsOrDefault());
    }
}
