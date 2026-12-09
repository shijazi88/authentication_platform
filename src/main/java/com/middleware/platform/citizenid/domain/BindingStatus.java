package com.middleware.platform.citizenid.domain;

/**
 * {@code ISSUED}: QR token handed to the provider · {@code CLAIMED}: the app holds the secret ·
 * {@code ACTIVE}: first code accepted · {@code LOCKED}: too many wrong codes, for a while ·
 * {@code REVOKED}: never usable again.
 */
public enum BindingStatus {
    ISSUED, CLAIMED, ACTIVE, LOCKED, REVOKED
}
