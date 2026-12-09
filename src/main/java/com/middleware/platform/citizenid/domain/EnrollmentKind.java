package com.middleware.platform.citizenid.domain;

/**
 * {@code ENROLLMENT}: a first Yemen ID, or a new one after it was revoked ·
 * {@code DEVICE_CHANGE}: an active citizen moving to a new phone (spec §4.5).
 * Both run the same steps.
 */
public enum EnrollmentKind {
    ENROLLMENT, DEVICE_CHANGE
}
