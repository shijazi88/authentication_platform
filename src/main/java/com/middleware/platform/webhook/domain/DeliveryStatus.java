package com.middleware.platform.webhook.domain;

/** {@code DEAD}: every retry failed; a person can send it again from the portal. */
public enum DeliveryStatus {
    PENDING, DELIVERED, DEAD
}
