package com.middleware.platform.citizenid.service;

import com.middleware.platform.catalog.domain.ServiceDefinition;
import com.middleware.platform.catalog.service.CatalogService;
import com.middleware.platform.citizenid.config.CidEnrollmentProperties;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.BankFacingMessages;
import com.middleware.platform.common.error.ErrorCode;
import com.middleware.platform.connector.spi.ConnectorRegistry;
import com.middleware.platform.connector.spi.ConnectorRequest;
import com.middleware.platform.connector.spi.ConnectorResponse;
import com.middleware.platform.connector.spi.VerdictNormalizer;
import com.middleware.platform.gateway.imagecheck.FingerprintImageValidator;
import com.middleware.platform.gateway.imagecheck.ImageRejectedException;
import com.middleware.platform.gateway.imagecheck.ImageInfo;
import com.middleware.platform.gateway.imagecheck.ImageValidationResult;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * One fingerprint, one MOI call — shared by enrollment, consent and (later)
 * biometric confirmations. A bad capture is refused here, before MOI, and
 * never counts as an attempt.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CidFingerprintService {

    private static final String MOI_SERVICE = "YEMEN_ID";
    private static final String MOI_OPERATION = "verify";

    private final FingerprintImageValidator imageValidator;
    private final CatalogService catalog;
    private final ConnectorRegistry connectors;
    private final CidEnrollmentProperties props;
    private final DemoFingerprints demo;
    private final CidFingerprintChecks checks;

    public record Capture(int fingerPosition, String image) {}

    public record Outcome(boolean match, ConnectorResponse response) {}

    /** Reads {@code fingerPosition} and {@code image} from a decrypted app payload. */
    public static Capture capture(Map<String, Object> payload) {
        Object pos = payload.get("fingerPosition");
        if (!(pos instanceof Number n) || n.intValue() < 1 || n.intValue() > 10) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "fingerPosition must be 1–10");
        }
        Object image = payload.get("image");
        if (!(image instanceof String s) || s.isBlank()) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "image is required");
        }
        return new Capture(n.intValue(), s);
    }

    /** Throws 1003 / 1004 for a capture MOI would not accept, 1514 for a real one while those are off. */
    public void validate(Capture capture, String context) {
        validate(capture, context, null);
    }

    /**
     * As {@link #validate(Capture, String)}, and records the check for support (V35) when {@code ctx}
     * is given. Returns the check's id, to pass on to {@link #match}; null when nothing was recorded.
     */
    public UUID validate(Capture capture, String context, CidFingerprintChecks.Context ctx) {
        UUID checkId = ctx == null ? null : safe(() -> checks.start(ctx, capture.fingerPosition(), demo.applies(capture)));
        try {
            demo.refuseIfReal(capture);
        } catch (ApplicationException ex) {
            record(checkId, "REAL_OFF", ex);
            throw ex;
        }
        if (demo.applies(capture)) return checkId;   // test servers only
        ImageValidationResult check = imageValidator.validate(capture.image(), props.minNfiq2());
        if (checkId != null) safe(() -> { checks.quality(checkId, check); return null; });
        // Quality figures for every capture (never the image), so the CID NFIQ 2 minimum can be
        // calibrated on real phone-camera captures.
        if (check.rejected()) {
            log.info("CID {}: fingerprint rejected before MOI (NFIQ 2 {}, finger {}, {}): {}", context,
                    check.nfiq2Score(), capture.fingerPosition(), describe(check.info()), check.message());
            ImageRejectedException ex = new ImageRejectedException(ImageRejectedException.codeFor(check.reason()),
                    imageValidator.currentSettings().bankMessage(check.reason()), null);
            if (checkId != null) {
                Integer code = ex.getErrorCode() == null ? null : ex.getErrorCode().code();
                safe(() -> { checks.finish(checkId, "QUALITY_REJECTED", code, check.message(), null, null); return null; });
            }
            throw ex;
        }
        log.info("CID {}: fingerprint accepted ({}, NFIQ 2 {}, finger {}, {}){}", context, check.status(),
                check.nfiq2Score(), capture.fingerPosition(), describe(check.info()),
                check.message() == null ? "" : ": " + check.message());
        return checkId;
    }

    private void record(UUID checkId, String outcome, ApplicationException ex) {
        if (checkId == null) return;
        Integer code = ex.getErrorCode() == null ? null : ex.getErrorCode().code();
        safe(() -> { checks.finish(checkId, outcome, code, ex.getMessage(), null, null); return null; });
    }

    /** The support trail must never break a citizen's request. */
    private static <T> T safe(Supplier<T> write) {
        try {
            return write.get();
        } catch (RuntimeException ex) {
            log.warn("CID fingerprint check not recorded: {}", ex.toString());
            return null;
        }
    }

    private static String describe(ImageInfo info) {
        if (info == null) return "image not inspected";
        String ratio = info.compressionRatio() == null ? "" : String.format(java.util.Locale.ROOT, " %.1f:1", info.compressionRatio());
        return info.format() + " " + info.width() + "x" + info.height()
                + (info.ppi() == null ? "" : " " + info.ppi() + " ppi") + ratio + " " + info.bytes() + " bytes";
    }

    /**
     * Calls MOI. {@code requestId} becomes the MOI call log's transaction id; {@code tenantId}
     * is the service provider, or null for platform-cost calls such as enrollment.
     * MOI failures are not counted as attempts by the callers.
     */
    public Outcome match(UUID requestId, UUID tenantId, String nationalNumber, Capture capture, String channel) {
        return match(requestId, tenantId, nationalNumber, capture, channel, null);
    }

    /** As {@link #match(UUID, UUID, String, Capture, String)}, completing check {@code checkId} (may be null). */
    public Outcome match(UUID requestId, UUID tenantId, String nationalNumber, Capture capture, String channel,
                         UUID checkId) {
        try {
            demo.refuseIfReal(capture);   // never reaches MOI while real fingerprints are off
        } catch (ApplicationException ex) {
            record(checkId, "REAL_OFF", ex);
            throw ex;
        }
        if (demo.applies(capture)) {   // test servers only
            Outcome o = demo.answer(requestId, nationalNumber, capture);
            if (checkId != null) {
                safe(() -> { checks.finish(checkId, o.match() ? "DEMO_MATCH" : "DEMO_NO_MATCH", null, null, null, null);
                    return null; });
            }
            return o;
        }
        long started = System.nanoTime();
        try {
            Outcome o = callMoi(requestId, tenantId, nationalNumber, capture, channel);
            if (checkId != null) {
                String verdict = VerdictNormalizer.verdictOf(o.response().payload());
                String outcome = o.match() ? "MATCH" : (verdict == null ? "NO_MATCH" : verdict);
                long ms = (System.nanoTime() - started) / 1_000_000;
                safe(() -> { checks.finish(checkId, outcome, null, null, requestId, ms); return null; });
            }
            return o;
        } catch (ApplicationException ex) {
            if (checkId != null) {
                long ms = (System.nanoTime() - started) / 1_000_000;
                ErrorCode code = ex.getErrorCode();
                String outcome = code == ErrorCode.NOT_FOUND ? "NOT_FOUND" : "MOI_ERROR";
                // The internal reason (e.g. "MOI login call failed: …"), not the bank-facing text.
                String reason = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
                safe(() -> { checks.finish(checkId, outcome, code == null ? null : code.code(), reason, requestId, ms);
                    return null; });
            }
            throw ex;
        }
    }

    private Outcome callMoi(UUID requestId, UUID tenantId, String nationalNumber, Capture capture, String channel) {
        Map<String, Object> biometrics = new LinkedHashMap<>();
        biometrics.put("fingerPosition", capture.fingerPosition());
        biometrics.put("image", capture.image());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("nationalNumber", nationalNumber);
        payload.put("biometrics", biometrics);

        ServiceDefinition service = catalog.getServiceByCode(MOI_SERVICE);
        ConnectorResponse response;
        try {
            response = connectors.require(service.getConnectorKey()).invoke(new ConnectorRequest(
                    MOI_OPERATION, tenantId, requestId, payload, Map.of("channel", channel)));
        } catch (ApplicationException ex) {
            log.warn("CID {}: MOI call {} failed: {}", channel, requestId, ex.getMessage());
            throw new ApplicationException(ex.getErrorCode(),
                    BankFacingMessages.forBank(ex.getErrorCode(), ex.getMessage()), ex);
        } catch (CallNotPermittedException ex) {
            log.warn("CID {}: MOI circuit breaker open", channel);
            throw new ApplicationException(ErrorCode.CONNECTOR_UNAVAILABLE,
                    BankFacingMessages.forBank(ErrorCode.CONNECTOR_UNAVAILABLE, null), ex);
        } catch (RuntimeException ex) {
            log.error("CID {}: MOI call {} failed", channel, requestId, ex);
            throw new ApplicationException(ErrorCode.CONNECTOR_ERROR,
                    BankFacingMessages.forBank(ErrorCode.CONNECTOR_ERROR, null), ex);
        }
        return new Outcome("MATCH".equals(VerdictNormalizer.verdictOf(response.payload())), response);
    }
}
