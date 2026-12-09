package com.middleware.platform.citizenid.domain;

import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;

/**
 * One canonical form for a national number before it is hashed or encrypted,
 * so {@code 2132-7404-0424} and {@code 213274040424} find the same citizen.
 */
public final class NationalNumbers {

    private static final int DIGITS = 12;

    private NationalNumbers() {}

    /** The 12 digits, without dashes or spaces. */
    public static String canonical(String raw) {
        if (raw == null) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "nationalNumber is required");
        }
        String digits = raw.replace("-", "").replace(" ", "").trim();
        if (digits.length() != DIGITS || !digits.chars().allMatch(c -> c >= '0' && c <= '9')) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "nationalNumber must be 12 digits");
        }
        return digits;
    }
}
