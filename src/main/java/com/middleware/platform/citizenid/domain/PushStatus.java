package com.middleware.platform.citizenid.domain;

/**
 * {@code PENDING}: waiting to be sent (first try or a retry) · {@code SENDING}: claimed by a sender ·
 * {@code SENT}: accepted by FCM / APNs · {@code FAILED}: refused, invalid token or out of retries ·
 * {@code SKIPPED}: no token or the push service is not configured · {@code EXPIRED}: too old to send.
 */
public enum PushStatus {
    PENDING, SENDING, SENT, FAILED, SKIPPED, EXPIRED
}
