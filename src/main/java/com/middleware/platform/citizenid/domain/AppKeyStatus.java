package com.middleware.platform.citizenid.domain;

/** Only one app key is {@code ACTIVE}; retired keys still decrypt until the apps refresh. */
public enum AppKeyStatus {
    ACTIVE, RETIRED
}
