package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.domain.CidFingerprintCheck;
import com.middleware.platform.citizenid.repo.CidFingerprintCheckRepository;
import com.middleware.platform.common.util.Ids;
import com.middleware.platform.gateway.imagecheck.ImageInfo;
import com.middleware.platform.gateway.imagecheck.ImageValidationResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Writes the support trail of fingerprint checks (V35). Each write commits on its own, so a check
 * is kept even when the request that carried it fails, and a failed write never breaks the flow.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CidFingerprintChecks {

    private final CidFingerprintCheckRepository checks;

    /** The flow a fingerprint arrived in. */
    public record Context(String flow, UUID flowId, UUID citizenId, UUID providerId) {}

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UUID start(Context ctx, int fingerPosition, boolean demo) {
        try {
            CidFingerprintCheck c = new CidFingerprintCheck();
            c.setId(Ids.uuidV7());
            Instant now = Instant.now();
            c.setCreatedAt(now);
            c.setUpdatedAt(now);
            c.setFlow(ctx.flow());
            c.setFlowId(ctx.flowId());
            c.setCitizenId(ctx.citizenId());
            c.setProviderId(ctx.providerId());
            c.setFingerPosition(fingerPosition);
            c.setDemo(demo);
            c.setOutcome("PENDING");
            return checks.save(c).getId();
        } catch (RuntimeException ex) {
            log.warn("CID fingerprint check not recorded: {}", ex.toString());
            return null;
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void quality(UUID id, ImageValidationResult result) {
        update(id, c -> {
            ImageInfo info = result.info();
            if (info != null) {
                c.setImageFormat(info.format() == null ? null : info.format().name());
                c.setImageWidth(info.width());
                c.setImageHeight(info.height());
                c.setImageBytes(info.bytes());
                c.setPpi(info.ppi());
                c.setWsqRatio(info.compressionRatio());
            }
            c.setNfiq2(result.nfiq2Score());
            c.setQualityStatus(result.status() == null ? null : result.status().name());
            c.setQualityMessage(clip(result.message()));
        });
    }

    /** Final outcome; {@code moiRequestId}/{@code moiDurationMs} only when MOI was called. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void finish(UUID id, String outcome, Integer errorCode, String errorMessage,
                       UUID moiRequestId, Long moiDurationMs) {
        update(id, c -> {
            c.setOutcome(outcome);
            c.setErrorCode(errorCode);
            c.setErrorMessage(clip(errorMessage));
            if (moiRequestId != null) c.setMoiRequestId(moiRequestId);
            if (moiDurationMs != null) c.setMoiDurationMs(moiDurationMs);
        });
    }

    private void update(UUID id, Consumer<CidFingerprintCheck> change) {
        if (id == null) return;
        try {
            checks.findById(id).ifPresent(c -> {
                change.accept(c);
                c.setUpdatedAt(Instant.now());
                checks.save(c);
            });
        } catch (RuntimeException ex) {
            log.warn("CID fingerprint check {} not updated: {}", id, ex.toString());
        }
    }

    private static String clip(String s) {
        return s == null || s.length() <= 512 ? s : s.substring(0, 509) + "...";
    }
}
