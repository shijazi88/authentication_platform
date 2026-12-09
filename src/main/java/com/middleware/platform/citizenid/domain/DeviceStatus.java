package com.middleware.platform.citizenid.domain;

/** A citizen has at most one {@code ACTIVE} device (enforced by {@code uk_cid_device_active}). */
public enum DeviceStatus {
    ACTIVE, REPLACED, REVOKED
}
