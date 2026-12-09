package com.middleware.platform.citizenid.domain;

/** Steps of an enrollment session (spec §4.1). {@code REVIEW} goes to the admin queue. */
public enum EnrollmentStatus {
    STARTED, DOCUMENT_OK, BIOMETRIC_OK, COMPLETED, REVIEW, FAILED
}
