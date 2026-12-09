package com.middleware.platform.citizenid.security;

import com.middleware.platform.citizenid.domain.DevicePlatform;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.nimbusds.jose.jwk.ECKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Stand-in until the Play Integrity and App Attest checks are built (they need
 * the Google Cloud project and Apple keys from Phase 0).
 *
 * <ul>
 *   <li>{@code required} (default): every attestation is refused, so no environment can
 *       enroll citizens without real attestation by mistake.</li>
 *   <li>{@code off}: accepted without checking — development and test only.</li>
 * </ul>
 */
@Slf4j
@Component
public class ConfiguredAttestationVerifier implements AppAttestationVerifier {

    private final boolean off;

    public ConfiguredAttestationVerifier(@Value("${platform.cid.attestation.mode:required}") String mode) {
        this.off = "off".equalsIgnoreCase(mode);
        if (off) {
            log.warn("CID app attestation is OFF — development and test only.");
        }
    }

    @Override
    public void verifyAppToken(String token) {
        refuseUnlessOff();
    }

    @Override
    public void verifyKeyAttestation(DevicePlatform platform, ECKey publicKey, String attestation) {
        refuseUnlessOff();
    }

    private void refuseUnlessOff() {
        if (!off) {
            throw new ApplicationException(ErrorCode.FORBIDDEN,
                    "This app could not be verified. Please install the official Yemen ID app.");
        }
    }
}
