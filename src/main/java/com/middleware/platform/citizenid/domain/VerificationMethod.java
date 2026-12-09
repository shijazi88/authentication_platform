package com.middleware.platform.citizenid.domain;

/**
 * How a citizen confirms a step, ranked by strength (spec §1, §8), with the
 * catalog operation each one is billed as.
 */
public enum VerificationMethod {
    /** A 6-digit code from the built-in authenticator, collected by the provider. */
    OTP(1, "auth_otp"),
    /** Approve in the app; the decision is signed by the device key. */
    PUSH(2, "auth_push"),
    /** A fresh fingerprint matched at MOI (face in Phase 4). */
    BIOMETRIC(3, "auth_bio");

    private final int rank;
    private final String operation;

    VerificationMethod(int rank, String operation) {
        this.rank = rank;
        this.operation = operation;
    }

    public int rank() { return rank; }

    public String operation() { return operation; }
}
