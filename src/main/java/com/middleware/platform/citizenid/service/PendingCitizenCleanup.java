package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.domain.CidCitizen;
import com.middleware.platform.citizenid.domain.CidEnrollment;
import com.middleware.platform.citizenid.domain.CitizenStatus;
import com.middleware.platform.citizenid.domain.EnrollmentStatus;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.repo.CidEnrollmentRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Removes citizens whose enrollment was never finished. An enrollment start creates the citizen
 * (PENDING) before any check, so a mistyped or abandoned number would otherwise stay in the admin
 * citizens list for ever and keep an encrypted national number nobody verified.
 *
 * <p>A citizen is removed only when it is PENDING, never enrolled, and none of its enrollments has
 * moved for {@code platform.cid.enrollment.pending-retention} (default 24 h) or is waiting for
 * review. The enrollment rows stay for support (Enrollments tab, MOI cost trace): open ones are
 * closed as {@code FAILED / ABANDONED} and keep the masked number; the database clears their
 * citizen and ID card links (V36). The scanned ID card row is deleted with the citizen.
 */
@Slf4j
@Component
public class PendingCitizenCleanup {

    static final String ABANDONED = "ABANDONED";
    private static final int BATCH = 200;

    private final CidCitizenRepository citizens;
    private final CidEnrollmentRepository enrollments;
    private final EnvelopeEncryptor encryptor;
    private final TransactionTemplate tx;
    private final Duration retention;

    public PendingCitizenCleanup(CidCitizenRepository citizens,
                                 CidEnrollmentRepository enrollments,
                                 EnvelopeEncryptor encryptor,
                                 TransactionTemplate tx,
                                 @Value("${platform.cid.enrollment.pending-retention:PT24H}") Duration retention) {
        this.citizens = citizens;
        this.enrollments = enrollments;
        this.encryptor = encryptor;
        this.tx = tx;
        this.retention = retention;
    }

    @Scheduled(fixedDelayString = "${platform.cid.enrollment.pending-cleanup-interval:PT1H}",
            initialDelayString = "${platform.cid.enrollment.pending-cleanup-initial-delay:PT5M}")
    public void run() {
        purge(Instant.now());
    }

    /** Removes the unfinished citizens idle before {@code now - retention}; returns how many. */
    public int purge(Instant now) {
        Instant before = now.minus(retention);
        int removed = 0;
        List<String> ids;
        do {
            ids = citizens.findAbandonedPendingIds(before, BATCH);
            int batchRemoved = 0;
            for (String id : ids) {
                try {
                    if (Boolean.TRUE.equals(tx.execute(s -> remove(UUID.fromString(id), before, now)))) {
                        batchRemoved++;
                    }
                } catch (RuntimeException ex) {
                    log.warn("Could not remove unfinished Yemen ID citizen {}: {}", id, ex.getMessage());
                }
            }
            removed += batchRemoved;
            if (batchRemoved == 0) break;   // nothing removable left in this batch: stop, don't loop on it
        } while (ids.size() == BATCH);
        if (removed > 0) {
            log.info("Removed {} unfinished Yemen ID enrollment(s) idle for more than {}", removed, retention);
        }
        return removed;
    }

    private boolean remove(UUID id, Instant before, Instant now) {
        CidCitizen c = citizens.findById(id).orElse(null);
        if (c == null || c.getStatus() != CitizenStatus.PENDING || c.getEnrolledAt() != null) return false;
        List<CidEnrollment> rows = enrollments.findByCitizenId(id);
        // Re-check inside the transaction: a new start since the query keeps the citizen.
        if (rows.stream().anyMatch(e -> !e.getUpdatedAt().isBefore(before)
                || e.getStatus() == EnrollmentStatus.REVIEW)) {
            return false;
        }
        String masked = mask(c);
        for (CidEnrollment e : rows) {
            if (e.getStatus() != EnrollmentStatus.COMPLETED && e.getStatus() != EnrollmentStatus.FAILED) {
                e.setStatus(EnrollmentStatus.FAILED);
                e.setFailureReason(ABANDONED);
            }
            e.setMaskedNumber(masked);
            e.setUpdatedAt(now);
        }
        enrollments.saveAllAndFlush(rows);
        citizens.delete(c);
        citizens.flush();
        return true;
    }

    private String mask(CidCitizen c) {
        String number = encryptor.decrypt(c.getNationalNumberEnc(), EnrollmentService.NUMBER_CONTEXT);
        return "XXXX-XXXX-" + number.substring(number.length() - 4);
    }
}
