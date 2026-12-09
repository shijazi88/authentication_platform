package com.middleware.platform.citizenid.domain;

/** Lifecycle of a citizen record (spec §3.1). */
public enum CitizenStatus {
    PENDING, ACTIVE, SUSPENDED, REVOKED
}
