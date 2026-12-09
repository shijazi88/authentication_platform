package com.middleware.platform.citizenid.security;

import com.middleware.platform.citizenid.domain.CidDevice;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.jwk.ECKey;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * The citizen's signed decision on a consent or a challenge step (spec §6):
 * an ES256 JWS by the device key over
 * {@code {typ: "cid-decision", id, decision, displayHash, method?, iat}}.
 * It is kept as evidence for disputes.
 */
public final class DecisionSignatures {

    private static final Duration MAX_AGE = Duration.ofMinutes(5);

    private DecisionSignatures() {}

    /**
     * @param expectedMethod the step's method for a challenge, or null for a consent
     */
    public static void verify(String compact, CidDevice device, String id, String decision, String displayHash,
                              String expectedMethod) {
        try {
            JWSObject jws = JWSObject.parse(compact);
            if (!JWSAlgorithm.ES256.equals(jws.getHeader().getAlgorithm())
                    || !jws.verify(new ECDSAVerifier(ECKey.parse(device.getPublicKeyJwk())))) {
                throw new ApplicationException(ErrorCode.UNAUTHENTICATED, "Invalid decision signature");
            }
            Map<String, Object> p = jws.getPayload().toJSONObject();
            boolean matches = "cid-decision".equals(p.get("typ"))
                    && id.equals(p.get("id"))
                    && decision.equals(p.get("decision"))
                    && displayHash.equals(p.get("displayHash"))
                    && (expectedMethod == null || expectedMethod.equals(p.get("method")))
                    && p.get("iat") instanceof Number iat
                    && Duration.between(Instant.ofEpochSecond(iat.longValue()), Instant.now()).abs()
                            .compareTo(MAX_AGE) <= 0;
            if (!matches) {
                throw new ApplicationException(ErrorCode.UNAUTHENTICATED,
                        "The signed decision does not match this request");
            }
        } catch (ApplicationException e) {
            throw e;
        } catch (Exception e) {
            throw new ApplicationException(ErrorCode.UNAUTHENTICATED, "Invalid decision signature");
        }
    }
}
