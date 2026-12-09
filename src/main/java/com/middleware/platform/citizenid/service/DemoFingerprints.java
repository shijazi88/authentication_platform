package com.middleware.platform.citizenid.service;

import com.middleware.platform.connector.spi.ConnectorResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * TEST SERVERS ONLY. Until the ID card / fingerprint SDK exists, the app sends demo captures:
 * base64 "GOOD" (match) or "BAD" (no match). With {@code platform.cid.demo-fingerprints=true}
 * those two exact values are answered here without MOI, with a made-up identity. Any other
 * capture goes through image validation and MOI as usual. Bank verifications are untouched.
 *
 * <p>Two locks: only the two demo values, and only while app attestation is off — production
 * runs with attestation required, so the flag is inert there even if set by mistake.
 */
@Slf4j
@Component
public class DemoFingerprints {

    static final String MATCHING = "R09PRA==";
    static final String NOT_MATCHING = "QkFE";

    private final boolean enabled;

    public DemoFingerprints(@Value("${platform.cid.demo-fingerprints:false}") boolean requested,
                            @Value("${platform.cid.attestation.mode:required}") String attestationMode) {
        this.enabled = requested && "off".equalsIgnoreCase(attestationMode);
        if (enabled) {
            log.warn("CID DEMO FINGERPRINTS ON — the app's demo captures are answered without MOI. Test servers only.");
        } else if (requested) {
            log.warn("platform.cid.demo-fingerprints is ignored: it works only with app attestation off (test servers).");
        }
    }

    public boolean applies(CidFingerprintService.Capture capture) {
        return enabled && (MATCHING.equals(capture.image()) || NOT_MATCHING.equals(capture.image()));
    }

    /** The answer MOI would give, without calling it; the identity is made up. */
    public CidFingerprintService.Outcome answer(UUID requestId, String nationalNumber, CidFingerprintService.Capture capture) {
        boolean match = MATCHING.equals(capture.image());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("transaction", Map.of("id", requestId.toString(), "timestamp", Instant.now().toString()));
        payload.put("verification", Map.of("verification", match ? "MATCH" : "NO_MATCH", "status", match ? "MATCH" : "NO_MATCH"));
        if (match) {
            payload.put("person", Map.of(
                    "nationalNumber", nationalNumber,
                    "demographics", Map.of(
                            "names", Map.of("arabic", Map.of("full", "مواطن تجريبي"), "latin", Map.of("full", "DEMO CITIZEN")),
                            "dateOfBirth", "1990-01-01",
                            "gender", "M")));
        }
        log.info("CID demo fingerprint answered without MOI: {} ({})", match ? "MATCH" : "NO_MATCH", requestId);
        return new CidFingerprintService.Outcome(match, new ConnectorResponse(200, "demo-" + requestId, payload, 0));
    }
}
