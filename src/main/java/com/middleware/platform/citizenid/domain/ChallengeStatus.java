package com.middleware.platform.citizenid.domain;

public enum ChallengeStatus {
    /** {@code CANCELLED}: ended by the platform, e.g. when the citizen moved to a new phone. */
    PENDING, APPROVED, REJECTED, FAILED, EXPIRED, CANCELLED
}
