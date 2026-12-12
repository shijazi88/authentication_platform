package com.middleware.platform.citizenid.api;

import com.middleware.platform.citizenid.domain.ChallengeStatus;
import com.middleware.platform.citizenid.domain.BindingStatus;
import com.middleware.platform.citizenid.domain.ConsentStatus;
import com.middleware.platform.citizenid.service.CidRelationsService;
import com.middleware.platform.citizenid.dto.CidRelations;
import com.middleware.platform.citizenid.domain.CitizenStatus;
import com.middleware.platform.citizenid.domain.EnrollmentStatus;
import com.middleware.platform.citizenid.dto.AdminCidCounts;
import com.middleware.platform.citizenid.dto.AdminCitizenDetail;
import com.middleware.platform.citizenid.dto.AdminCitizenSummary;
import com.middleware.platform.citizenid.dto.AdminEnrollmentSummary;
import com.middleware.platform.citizenid.service.CidAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Yemen ID for the support team. Read: Super Admin, Operation, Support, Auditor
 * (not Finance, not the central-bank regulator). Write: Super Admin, Operation.
 */
@RestController
@RequestMapping("/admin/cid")
@RequiredArgsConstructor
public class CidAdminController {

    private final CidAdminService admin;
    private final CidRelationsService relations;

    @GetMapping("/counts")
    public AdminCidCounts counts() {
        return admin.counts();
    }

    @GetMapping("/citizens")
    public Page<AdminCitizenSummary> citizens(@RequestParam(required = false) CitizenStatus status,
                                              @RequestParam(required = false) String q,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "25") int size) {
        return admin.citizens(status, q, PageRequest.of(page, Math.min(size, 100),
                Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @GetMapping("/citizens/{id}")
    public AdminCitizenDetail citizen(@PathVariable UUID id) {
        return admin.citizen(id);
    }

    /** ACTIVE ⇄ SUSPENDED, or REVOKED (final). */
    @PostMapping("/citizens/{id}/status")
    public AdminCitizenDetail setStatus(@PathVariable UUID id, @RequestParam CitizenStatus status) {
        return admin.setStatus(id, status);
    }

    @GetMapping("/enrollments")
    public Page<AdminEnrollmentSummary> enrollments(@RequestParam(required = false) EnrollmentStatus status,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "25") int size) {
        return admin.enrollments(status, PageRequest.of(page, Math.min(size, 100),
                Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @PostMapping("/enrollments/{id}/close")
    public AdminEnrollmentSummary closeReview(@PathVariable UUID id) {
        return admin.closeReview(id);
    }

    // ---- relationships between service providers and citizens (spec §5.6)

    @GetMapping("/consents")
    public Page<CidRelations.ConsentRow> consents(@RequestParam(required = false) UUID providerId,
                                                  @RequestParam(required = false) UUID citizenId,
                                                  @RequestParam(required = false) ConsentStatus status,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "25") int size) {
        return relations.consents(providerId, citizenId, status, PageRequest.of(page, Math.min(size, 100)));
    }

    @GetMapping("/authenticators")
    public Page<CidRelations.AuthenticatorRow> authenticators(@RequestParam(required = false) UUID providerId,
                                                              @RequestParam(required = false) UUID citizenId,
                                                              @RequestParam(required = false) BindingStatus status,
                                                              @RequestParam(defaultValue = "0") int page,
                                                              @RequestParam(defaultValue = "25") int size) {
        return relations.authenticators(providerId, citizenId, status, PageRequest.of(page, Math.min(size, 100)));
    }

    @GetMapping("/challenges")
    public Page<CidRelations.ChallengeRow> challenges(@RequestParam(required = false) UUID providerId,
                                                      @RequestParam(required = false) UUID citizenId,
                                                      @RequestParam(required = false) ChallengeStatus status,
                                                      @RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "25") int size) {
        return relations.challenges(providerId, citizenId, status, PageRequest.of(page, Math.min(size, 100)));
    }

    /** Fingerprint checks (quality + MOI answer) for support; see V35. */
    @GetMapping("/fingerprint-checks")
    public Page<CidRelations.FingerprintCheckRow> fingerprintChecks(@RequestParam(required = false) String flow,
                                                                    @RequestParam(required = false) String outcome,
                                                                    @RequestParam(required = false) UUID citizenId,
                                                                    @RequestParam(required = false) UUID flowId,
                                                                    @RequestParam(required = false) UUID providerId,
                                                                    @RequestParam(defaultValue = "0") int page,
                                                                    @RequestParam(defaultValue = "25") int size) {
        return relations.fingerprintChecks(flow, outcome, citizenId, flowId, providerId,
                PageRequest.of(page, Math.min(size, 100)));
    }

        @GetMapping("/providers/{providerId}/counts")
    public CidRelations.ProviderCounts providerCounts(@PathVariable UUID providerId) {
        return relations.counts(providerId);
    }
}
