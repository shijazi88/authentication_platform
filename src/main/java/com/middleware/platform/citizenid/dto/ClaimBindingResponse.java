package com.middleware.platform.citizenid.dto;

import java.util.UUID;

/**
 * {@code encryptedSecret} is a JWE (ECDH-ES+A256KW, A256GCM) to the device's own key
 * holding {@code {secret (base32), algorithm, digits, period}}; nobody else can read it.
 */
public record ClaimBindingResponse(UUID bindingId, String providerName, String encryptedSecret,
                                   String algorithm, int digits, int period) {}
