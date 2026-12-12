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
        demo.refuseIfReal(capture);
        if (demo.applies(capture)) return;   // test servers only
        ImageValidationResult check = imageValidator.validate(capture.image(), props.minNfiq2());
        // Quality figures for every capture (never the image), so the CID NFIQ 2 minimum can be
        // calibrated on real phone-camera captures.
        if (check.rejected()) {
            log.info("CID {}: fingerprint rejected before MOI (NFIQ 2 {}, finger {}, {}): {}", context,
                    check.nfiq2Score(), capture.fingerPosition(), describe(check.info()), check.message());
            throw new ImageRejectedException(ImageRejectedException.codeFor(check.reason()),
                    imageValidator.currentSettings().bankMessage(check.reason()), null);
        }
        log.info("CID {}: fingerprint accepted ({}, NFIQ 2 {}, finger {}, {}){}", context, check.status(),
                check.nfiq2Score(), capture.fingerPosition(), describe(check.info()),
                check.message() == null ? "" : ": " + check.message());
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
        demo.refuseIfReal(capture);   // never reaches MOI while real fingerprints are off
        if (demo.applies(capture)) return demo.answer(requestId, nationalNumber, capture);   // test servers only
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
