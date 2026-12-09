package com.middleware.platform.citizenid.domain;

/**
 * {@code WAITING}: an earlier step is not done yet · {@code PENDING}: the step the citizen
 * is on · {@code SKIPPED}: never reached because the challenge ended earlier.
 */
public enum StepStatus {
    WAITING, PENDING, APPROVED, REJECTED, FAILED, EXPIRED, SKIPPED
}
