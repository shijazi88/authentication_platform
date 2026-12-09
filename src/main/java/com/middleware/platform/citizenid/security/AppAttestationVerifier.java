package com.middleware.platform.citizenid.security;

import com.middleware.platform.citizenid.domain.DevicePlatform;
import com.nimbusds.jose.jwk.ECKey;

/**
 * Proves a request comes from the genuine Yemen ID app on a real phone
 * (spec §6, §7): Play Integrity / App Attest for the app, Key Attestation /
 * App Attest for the device key. Throws when the proof is missing or invalid.
 */
public interface AppAttestationVerifier {

    /** Checks the app attestation token sent before enrollment ({@code X-App-Attestation}). */
    void verifyAppToken(String token);

    /** Checks that the device key was generated in the phone's secure hardware. */
    void verifyKeyAttestation(DevicePlatform platform, ECKey publicKey, String attestation);
}
