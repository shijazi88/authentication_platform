package com.middleware.platform.citizenid.dto;

import com.middleware.platform.citizenid.domain.DevicePlatform;
import com.middleware.platform.citizenid.domain.PushProvider;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * @param publicKeyJwk   the device's EC P-256 public key as a JWK object (no private part)
 * @param keyAttestation Android Key Attestation chain or iOS App Attest object
 */
public record BindDeviceRequest(
        @NotNull Map<String, Object> publicKeyJwk,
        @Size(max = 200_000) String keyAttestation,
        @NotNull DevicePlatform platform,
        PushProvider pushProvider,
        @Size(max = 1024) String pushToken
) {}
