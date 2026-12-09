package com.middleware.platform.citizenid.domain;

/** How the citizen was enrolled. v1 is always {@code DOC_FINGER}; face arrives in Phase 4. */
public enum EnrollmentLevel {
    DOC_FINGER, DOC_FACE_FINGER
}
