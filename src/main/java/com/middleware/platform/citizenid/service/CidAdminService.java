package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.citizenid.domain.*;
import com.middleware.platform.citizenid.dto.AdminCidCounts;
import com.middleware.platform.citizenid.dto.AdminCitizenDetail;
import com.middleware.platform.citizenid.dto.AdminCitizenSummary;
import com.middleware.platform.citizenid.dto.AdminEnrollmentSummary;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.repo.CidDeviceRepository;
import com.middleware.platform.citizenid.repo.CidEnrollmentRepository;
import com.middleware.platform.citizenid.repo.CidOtpBindingRepository;
import com.middleware.platform.citizenid.repo.CidPushMessageRepository;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The support team's view of Yemen ID (spec §13, Phase 1 item 13): citizens,
 * the enrollment review queue, and suspend / reactivate / revoke. National
 * numbers are shown masked. Status changes are audited by the admin audit
 * aspect like every other admin write.
 */
@Service
@RequiredArgsConstructor
public class CidAdminService {

    private static final Set<EnrollmentStatus> IN_PROGRESS =
            EnumSet.of(EnrollmentStatus.STARTED, EnrollmentStatus.DOCUMENT_OK, EnrollmentStatus.BIOMETRIC_OK);

    private final CidCitizenRepository citizens;
    private final CidDeviceRepository devices;
    private final CidEnrollmentRepository enrollments;
    private final CidOtpBindingRepository bindings;
    private final CidPushMessageRepository pushes;
    private final EnvelopeEncryptor encryptor;
    private final PepperedHasher hasher;

    @Transactional(readOnly = true)
    public AdminCidCounts counts() {
        return new AdminCidCounts(citizens.countByStatus(CitizenStatus.ACTIVE),
                citizens.countByStatus(CitizenStatus.PENDING), citizens.countByStatus(CitizenStatus.SUSPENDED),
                citizens.countByStatus(CitizenStatus.REVOKED), enrollments.countByStatus(EnrollmentStatus.REVIEW));
    }

    /** {@code q} is a full national number (found by its hash); otherwise the list is filtered by status. */
    @Transactional(readOnly = true)
    public Page<AdminCitizenSummary> citizens(CitizenStatus status, String q, Pageable page) {
        if (q != null && !q.isBlank()) {
            Optional<CidCitizen> hit = citizens.findByNationalNumberHash(hasher.hash(NationalNumbers.canonical(q)));
            List<AdminCitizenSummary> rows = hit.filter(c -> status == null || c.getStatus() == status)
                    .map(this::summary).stream().toList();
            return new PageImpl<>(rows, page, rows.size());
        }
        Page<CidCitizen> result = status == null ? citizens.findAll(page) : citizens.findByStatus(status, page);
        return result.map(this::summary);
    }

    @Transactional(readOnly = true)
    public AdminCitizenDetail citizen(UUID id) {
        CidCitizen c = citizens.findById(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Citizen not found"));
        String masked = mask(c);
        return new AdminCitizenDetail(summary(c),
                devices.findByCitizenIdOrderByBoundAtDesc(id).stream()
                        .map(d -> new AdminCitizenDetail.Device(d.getId(), d.getPlatform().name(),
                                d.getPushProvider() == null ? null : d.getPushProvider().name(),
                                d.getPushTokenEnc() != null, d.getStatus().name(), d.getBoundAt(), d.getLastSeenAt()))
                        .toList(),
                enrollments.findTop20ByCitizenIdOrderByCreatedAtDesc(id).stream()
                        .map(e -> enrollment(e, masked)).toList(),
                pushes.findTop20ByCitizenIdOrderByCreatedAtDesc(id).stream()
                        .map(p -> new AdminCitizenDetail.Notification(p.getType(),
                                p.getProvider() == null ? null : p.getProvider().name(), p.getStatus().name(),
                                p.getAttempts(), p.getLastError(), p.getCreatedAt(), p.getSentAt()))
                        .toList());
    }

    /**
     * ACTIVE ⇄ SUSPENDED; anything but REVOKED → REVOKED. Revoking is final for the
     * current setup: the devices and every authenticator are revoked too, and the
     * citizen can only enroll again from scratch. Suspending or revoking also closes
     * any enrollment or move to a new phone still in progress.
     */
    @Transactional
    public AdminCitizenDetail setStatus(UUID id, CitizenStatus target) {
        CidCitizen c = citizens.findById(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Citizen not found"));
        CitizenStatus from = c.getStatus();
        boolean allowed = switch (target) {
            case SUSPENDED -> from == CitizenStatus.ACTIVE;
            case ACTIVE -> from == CitizenStatus.SUSPENDED;
            case REVOKED -> from != CitizenStatus.REVOKED;
            case PENDING -> false;
        };
        if (!allowed) {
            throw new ApplicationException(ErrorCode.CONFLICT, "A " + from + " citizen cannot become " + target);
        }
        Instant now = Instant.now();
        c.setStatus(target);
        c.setUpdatedAt(now);
        if (target != CitizenStatus.ACTIVE) {
            enrollments.findByCitizenIdAndStatusIn(id, IN_PROGRESS).forEach(e -> {
                e.setStatus(EnrollmentStatus.FAILED);
                e.setFailureReason("CITIZEN_" + target.name());
                e.setUpdatedAt(now);
            });
        }
        if (target == CitizenStatus.REVOKED) {
            devices.findByCitizenIdOrderByBoundAtDesc(id).stream()
                    .filter(d -> d.getStatus() == DeviceStatus.ACTIVE)
                    .forEach(d -> d.setStatus(DeviceStatus.REVOKED));
            bindings.findByCitizenIdAndStatusIn(id, EnumSet.complementOf(EnumSet.of(BindingStatus.REVOKED)))
                    .forEach(b -> {
                        b.setStatus(BindingStatus.REVOKED);
                        b.setBindingTokenEnc(null);
                        b.setUpdatedAt(now);
                    });
        }
        return citizen(id);
    }

    @Transactional(readOnly = true)
    public Page<AdminEnrollmentSummary> enrollments(EnrollmentStatus status, Pageable page) {
        // No status: every enrollment, newest first (the Enrollments tab); REVIEW is the support queue.
        return (status == null ? enrollments.findAll(page) : enrollments.findByStatus(status, page))
                .map(e -> enrollment(e, maskFor(e)));
    }

    /** Takes an enrollment off the review queue; the citizen may start a new one. */
    @Transactional
    public AdminEnrollmentSummary closeReview(UUID enrollmentId) {
        CidEnrollment e = enrollments.findById(enrollmentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Enrollment not found"));
        if (e.getStatus() != EnrollmentStatus.REVIEW) {
            throw new ApplicationException(ErrorCode.CONFLICT, "Only an enrollment under review can be closed");
        }
        e.setStatus(EnrollmentStatus.FAILED);
        e.setFailureReason("CLOSED_BY_SUPPORT");
        e.setUpdatedAt(Instant.now());
        return enrollment(e, maskFor(e));
    }

    private AdminCitizenSummary summary(CidCitizen c) {
        Optional<CidDevice> device = devices.findByCitizenIdAndStatus(c.getId(), DeviceStatus.ACTIVE);
        return new AdminCitizenSummary(c.getId(), mask(c), c.getStatus().name(), c.getEnrollmentLevel().name(),
                device.map(d -> d.getPlatform().name()).orElse(null), device.map(CidDevice::getLastSeenAt).orElse(null),
                c.getEnrolledAt(), c.getCreatedAt());
    }

    private static AdminEnrollmentSummary enrollment(CidEnrollment e, String masked) {
        return new AdminEnrollmentSummary(e.getId(), e.getCitizenId(), masked, e.getKind().name(), e.getStatus().name(),
                e.getFailureReason(), e.getDocumentAttempts(), e.getFingerprintAttempts(), e.getCreatedAt(),
                e.getCompletedAt());
    }

    /** The citizen's masked number, or the one kept on the enrollment after the citizen was removed. */
    private String maskFor(CidEnrollment e) {
        if (e.getCitizenId() == null) return e.getMaskedNumber() == null ? "" : e.getMaskedNumber();
        return citizens.findById(e.getCitizenId()).map(this::mask)
                .orElse(e.getMaskedNumber() == null ? "" : e.getMaskedNumber());
    }

    /** Last 4 digits only: {@code XXXX-XXXX-0424}. */
    private String mask(CidCitizen c) {
        String number = encryptor.decrypt(c.getNationalNumberEnc(), EnrollmentService.NUMBER_CONTEXT);
        return "XXXX-XXXX-" + number.substring(number.length() - 4);
    }
}
