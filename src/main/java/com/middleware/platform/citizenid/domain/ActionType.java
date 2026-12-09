package com.middleware.platform.citizenid.domain;

import java.util.List;

/**
 * What the citizen is asked to confirm. Sector-neutral, so banks, telecom
 * operators, insurers and government services share one list; each type
 * carries the platform's default (minimum) steps (spec §8).
 */
public enum ActionType {
    /** Sign in, view a balance or a statement. */
    LOGIN(List.of(VerificationMethod.OTP)),
    /** Payment or transfer to a saved recipient or between own accounts. */
    PAYMENT(List.of(VerificationMethod.PUSH)),
    /** First payment to a new recipient, or an amount above the provider's limit. */
    PAYMENT_NEW_RECIPIENT(List.of(VerificationMethod.PUSH, VerificationMethod.BIOMETRIC)),
    /** PIN or password change, card issue, SIM replacement. */
    CREDENTIAL_CHANGE(List.of(VerificationMethod.BIOMETRIC)),
    /** Raising transaction or spending limits. */
    LIMIT_CHANGE(List.of(VerificationMethod.BIOMETRIC)),
    /** Phone, email or address change. */
    PROFILE_CHANGE(List.of(VerificationMethod.PUSH)),
    OTHER(List.of(VerificationMethod.PUSH));

    private final List<VerificationMethod> defaultSteps;

    ActionType(List<VerificationMethod> defaultSteps) {
        this.defaultSteps = defaultSteps;
    }

    public List<VerificationMethod> defaultSteps() { return defaultSteps; }
}
