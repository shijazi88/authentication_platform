package com.middleware.platform.citizenid.service;

import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.middleware.platform.connector.spi.ConnectorResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * DEMO ONLY (test, and production until the SDK is ready). The demo app sends demo captures:
 * base64 "GOOD" (match) or "BAD" (no match). With {@code platform.cid.demo-fingerprints=true}
 * those two exact values are answered here without MOI, with a made-up identity. Any other
 * capture goes through image validation and MOI as usual. Bank verifications are untouched.
 *
 * <p>Two locks: only the two demo values, and only while app attestation is off.
 *
 * <p>{@code platform.cid.real-fingerprints=false} closes the other door: every capture that is
 * not a demo value is refused with 1514 before image checks and MOI, so a server can offer
 * Yemen ID with demo fingerprints while never sending a citizen's fingerprint to MOI
 * (production until the SDK is ready). Default true: real captures go to MOI as usual.
 */
@Slf4j
@Component
public class DemoFingerprints {

    static final String MATCHING = "R09PRA==";
    static final String NOT_MATCHING = "QkFE";

    private final boolean enabled;
    private final boolean realFingerprints;

    public DemoFingerprints(boolean requested, String attestationMode) {
        this(requested, attestationMode, true);
    }

    @Autowired
    public DemoFingerprints(@Value("${platform.cid.demo-fingerprints:false}") boolean requested,
                            @Value("${platform.cid.attestation.mode:required}") String attestationMode,
                            @Value("${platform.cid.real-fingerprints:true}") boolean realFingerprints) {
        this.enabled = requested && "off".equalsIgnoreCase(attestationMode);
        this.realFingerprints = realFingerprints;
        if (!realFingerprints) {
            log.warn("CID REAL FINGERPRINTS OFF — only demo captures are accepted; no Yemen ID fingerprint reaches MOI.");
        }
        if (enabled) {
            log.warn("CID DEMO FINGERPRINTS ON — the app's demo captures are answered without MOI.");
        } else if (requested) {
            log.warn("platform.cid.demo-fingerprints is ignored: it works only with app attestation off (test servers).");
        }
    }

    public boolean applies(CidFingerprintService.Capture capture) {
        return enabled && (MATCHING.equals(capture.image()) || NOT_MATCHING.equals(capture.image()));
    }

    /** Throws 1514 for a real capture while real fingerprints are switched off. */
    public void refuseIfReal(CidFingerprintService.Capture capture) {
        if (!realFingerprints && !applies(capture)) {
            log.info("CID real fingerprint refused: this server takes demo captures only");
            throw new ApplicationException(ErrorCode.REAL_FINGERPRINTS_OFF);
        }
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
