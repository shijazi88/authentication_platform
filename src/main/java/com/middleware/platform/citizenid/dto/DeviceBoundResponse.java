package com.middleware.platform.citizenid.dto;

import java.util.UUID;

/** {@code deviceId} is the {@code keyId} the app puts in every signed request. */
public record DeviceBoundResponse(UUID deviceId, String citizenStatus) {}
