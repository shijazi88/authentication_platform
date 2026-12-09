package com.middleware.platform.citizenid.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * The citizen's answer to a consent or a challenge step.
 *
 * @param decision    APPROVE or REJECT
 * @param jws         compact ES256 JWS by the device key over
 *                    {@code {typ:"cid-decision", id, decision, displayHash, method?, iat}}
 * @param fingerprint JWE of {@code {fingerPosition, image}} — required to approve a consent or a BIOMETRIC step
 */
public record AppDecisionRequest(@NotBlank String decision, @NotBlank String jws, EncryptedBody fingerprint) {}
