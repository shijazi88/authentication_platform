package com.middleware.platform.citizenid.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * @param decision    APPROVE or REJECT
 * @param jws         compact ES256 JWS by the device key over
 *                    {@code {typ:"cid-decision", id, decision, displayHash, iat}}
 * @param fingerprint JWE of {@code {fingerPosition, image}} — required to approve
 */
public record ConsentDecisionRequest(@NotBlank String decision, @NotBlank String jws, EncryptedBody fingerprint) {}
