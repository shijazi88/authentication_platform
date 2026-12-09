package com.middleware.platform.citizenid.dto;

import java.util.List;
import java.util.UUID;

/**
 * {@code deviceId} is the {@code keyId} the app puts in every signed request. After a
 * {@code DEVICE_CHANGE}, {@code authenticators} holds each provider's authenticator with a
 * new secret encrypted to this device's key (the old phone's codes no longer work);
 * it is empty for a first enrollment.
 */
public record DeviceBoundResponse(UUID deviceId, String citizenStatus, String kind,
                                  List<ClaimBindingResponse> authenticators) {}
