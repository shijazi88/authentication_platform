package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.domain.CidFingerprintCheck;

import com.middleware.platform.citizenid.config.CidChallengeProperties;
import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.citizenid.domain.*;
import com.middleware.platform.citizenid.dto.*;
import com.middleware.platform.citizenid.notify.PushSender;
import com.middleware.platform.citizenid.repo.*;
import com.middleware.platform.citizenid.security.CidPrincipal;
import com.middleware.platform.citizenid.security.DecisionSignatures;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.middleware.platform.common.tenant.TenantContext;
import com.middleware.platform.iam.domain.Tenant;
import com.middleware.platform.iam.repo.TenantRepository;
import com.middleware.platform.iam.service.PiiCryptoService;
import com.middleware.platform.subscription.dto.ResolvedEntitlement;
import com.middleware.platform.transactions.domain.Transaction;
import com.middleware.platform.webhook.domain.WebhookEvents;
import com.middleware.platform.webhook.service.WebhookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Transaction confirmation (spec §4.4): a service provider — any sector —
 * asks the citizen to confirm an action; the risk policy decides the steps
 * (OTP, PUSH, BIOMETRIC), which run in order. Each step's price is held at
 * creation and kept only when earned: an accepted code, an answered push, a
 * MOI verdict. Steps never reached are refunded.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChallengeService {

    private static final Set<String> DISPLAY_FIELDS =
            Set.of("amount", "currency", "recipientName", "recipientAccount", "note");
    private static final int MAX_DISPLAY_VALUE = 128;
    private static final Set<BindingStatus> USABLE_BINDING =
            EnumSet.of(BindingStatus.CLAIMED, BindingStatus.ACTIVE, BindingStatus.LOCKED);

    private final CidChallengeRepository challenges;
    private final CidChallengeStepRepository steps;
    private final CidConsentRepository consents;
    private final CidCitizenRepository citizens;
    private final CidDeviceRepository devices;
    private final CidOtpBindingRepository bindings;
    private final TenantRepository tenants;
    private final PiiCryptoService providerCrypto;
    private final CidAppKeyService appKeys;
    private final EnvelopeEncryptor encryptor;
    private final PepperedHasher hasher;
    private final CidFingerprintService fingerprints;
    private final CidBilling billing;
    private final PushSender push;
    private final WebhookService webhooks;
    private final CidChallengeProperties props;

    // ------------------------------------------------------ provider side

    @Transactional
    public ChallengeResponse create(TenantContext.TenantInfo tenant, EncryptedBody body) {
        Map<String, Object> req = providerCrypto.decrypt(OtpBindingService.requireJwe(body), tenant.tenantId());
        String number = NationalNumbers.canonical(str(req.get("nationalNumber")));
        ActionType action = parse(ActionType.class, req.get("actionType"), "actionType", false);
        VerificationMethod requested = parse(VerificationMethod.class, req.get("requestedMethod"), "requestedMethod", true);
        Map<String, String> display = display(req.get("display"));
        String reference = str(req.get("reference"));
        if (reference != null && reference.length() > 64) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "reference must be at most 64 characters");
        }

        CidCitizen citizen = citizens.findByNationalNumberHash(hasher.hash(number))
                .orElseThrow(() -> new ApplicationException(ErrorCode.CITIZEN_NOT_ENROLLED,
                        ErrorCode.CITIZEN_NOT_ENROLLED.defaultMessage()));
        switch (citizen.getStatus()) {
            case ACTIVE -> { }
            case SUSPENDED, REVOKED -> throw new ApplicationException(ErrorCode.CITIZEN_SUSPENDED,
                    ErrorCode.CITIZEN_SUSPENDED.defaultMessage());
            default -> throw new ApplicationException(ErrorCode.CITIZEN_NOT_ENROLLED,
                    ErrorCode.CITIZEN_NOT_ENROLLED.defaultMessage());
        }
        requireConsent(tenant.tenantId(), citizen);

        RiskPolicy.Plan plan = RiskPolicy.plan(action, requested);
        if (plan.steps().contains(VerificationMethod.OTP) && bindings
                .findFirstByTenantIdAndCitizenIdAndStatusInOrderByCreatedAtDesc(tenant.tenantId(), citizen.getId(),
                        USABLE_BINDING).isEmpty()) {
            throw new ApplicationException(ErrorCode.NO_ACTIVE_BINDING, ErrorCode.NO_ACTIVE_BINDING.defaultMessage());
        }
        Map<String, ResolvedEntitlement> prices = billing.checkAll(tenant,
                plan.steps().stream().map(VerificationMethod::operation).toList());

        Instant now = Instant.now();
        CidChallenge challenge = challenges.save(CidChallenge.builder()
                .tenantId(tenant.tenantId())
                .credentialId(tenant.credentialId())
                .citizenId(citizen.getId())
                .actionType(action)
                .requestedMethod(requested)
                .policyRaised(plan.raised())
                .displayPayload(display)
                .displayHash("")
                .providerReference(reference)
                .status(ChallengeStatus.PENDING)
                .currentStep(1)
                .expiresAt(now.plus(Duration.ofMinutes(props.ttlMinutesOrDefault())))
                .createdAt(now)
                .updatedAt(now)
                .build());
        challenge.setDisplayHash(displayHash(challenge, providerName(tenant.tenantId())));

        int order = 1;
        for (VerificationMethod method : plan.steps()) {
            ResolvedEntitlement e = prices.get(method.operation());
            Transaction tx = billing.hold(tenant, method.operation(), e);
            steps.save(CidChallengeStep.builder()
                    .challengeId(challenge.getId())
                    .stepOrder(order)
                    .method(method)
                    .status(order == 1 ? StepStatus.PENDING : StepStatus.WAITING)
                    .transactionId(tx.getId())
                    .unitPriceMinor(e.unitPriceMinor())
                    .currency(e.currency())
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
            order++;
        }
        notifyIfInApp(challenge, plan.steps().get(0));
        return response(challenge);
    }

    @Transactional(readOnly = true)
    public ChallengeResponse get(UUID tenantId, UUID challengeId) {
        return response(challenges.findByIdAndTenantId(challengeId, tenantId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Challenge not found")));
    }

    /**
     * Checked before a code is spent: the challenge must belong to this provider and
     * citizen, be pending, and be on an OTP step.
     */
    @Transactional(readOnly = true)
    public void requireOtpStep(UUID tenantId, UUID challengeId, UUID citizenId) {
        CidChallenge c = challenges.findByIdAndTenantId(challengeId, tenantId)
                .filter(ch -> ch.getCitizenId().equals(citizenId))
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Challenge not found"));
        requirePending(c);
        if (currentStep(c).getMethod() != VerificationMethod.OTP) {
            throw new ApplicationException(ErrorCode.CONFLICT, "The current step of this challenge is not a code");
        }
    }

    /** A code was accepted for the challenge's OTP step: keep its price and move on. Returns the step's transaction. */
    @Transactional
    public UUID completeOtpStep(UUID tenantId, UUID challengeId, UUID bindingId) {
        CidChallenge c = challenges.findByIdAndTenantId(challengeId, tenantId).orElseThrow();
        CidChallengeStep step = currentStep(c);
        Instant now = Instant.now();
        step.setStatus(StepStatus.APPROVED);
        step.setDecidedAt(now);
        step.setUpdatedAt(now);
        steps.save(step);
        billing.succeed(step.getTransactionId(), bindingId.toString(), 0,
                Map.of("challenge", c.getId().toString(), "method", "OTP"), Map.of("result", "VALID"), null);
        advance(c);
        return step.getTransactionId();
    }

    /**
     * Only a provider the citizen has approved may ask them to confirm actions: an approved
     * consent from this provider since the citizen's current enrollment. A move to a new phone
     * keeps the enrollment date (consents still count); a fresh enrollment after a revoke does
     * not (every provider asks again).
     */
    private void requireConsent(UUID tenantId, CidCitizen citizen) {
        Instant since = citizen.getEnrolledAt() == null ? Instant.EPOCH : citizen.getEnrolledAt();
        if (!consents.existsByTenantIdAndCitizenIdAndStatusAndDecidedAtGreaterThanEqual(
                tenantId, citizen.getId(), ConsentStatus.APPROVED, since)) {
            throw new ApplicationException(ErrorCode.CONSENT_REQUIRED, ErrorCode.CONSENT_REQUIRED.defaultMessage());
        }
    }

    // ----------------------------------------------------------- app side

    @Transactional(readOnly = true)
    public List<InboxResponse.ChallengeItem> inboxItems(CidPrincipal principal) {
        return challenges.findByCitizenIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                        principal.citizenId(), ChallengeStatus.PENDING, Instant.now()).stream()
                .map(c -> new InboxResponse.ChallengeItem(c.getId(), providerName(c.getTenantId()),
                        c.getActionType().name(), currentStep(c).getMethod().name(), c.getExpiresAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public AppChallengeView view(CidPrincipal principal, UUID challengeId) {
        CidChallenge c = own(principal, challengeId);
        List<CidChallengeStep> all = steps.findByChallengeIdOrderByStepOrder(c.getId());
        CidChallengeStep current = c.getStatus() == ChallengeStatus.PENDING ? currentStep(c) : null;
        return new AppChallengeView(c.getId(), providerName(c.getTenantId()), c.getActionType().name(),
                c.getDisplayPayload(), all.stream().map(ChallengeService::stepView).toList(),
                current == null ? null : current.getMethod().name(), c.getStatus().name(), c.getExpiresAt(),
                c.getDisplayHash(), current == null ? 0 : attemptsLeft(current));
    }

    /**
     * The citizen's answer to the current PUSH or BIOMETRIC step, signed by the
     * device over the display and the step's method. The MOI call is made outside a
     * database transaction.
     */
    public ChallengeDecisionResponse decide(CidPrincipal principal, UUID challengeId, AppDecisionRequest req) {
        CidChallenge c = own(principal, challengeId);
        requirePending(c);
        CidChallengeStep step = currentStep(c);
        if (step.getMethod() == VerificationMethod.OTP) {
            throw new ApplicationException(ErrorCode.CONFLICT,
                    "This step is confirmed with a code you give to the service provider.");
        }
        String decision = Optional.ofNullable(req.decision()).map(s -> s.trim().toUpperCase(Locale.ROOT)).orElse("");
        if (!decision.equals("APPROVE") && !decision.equals("REJECT")) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "decision must be APPROVE or REJECT");
        }
        CidDevice device = devices.findById(principal.deviceId()).orElseThrow();
        DecisionSignatures.verify(req.jws(), device, c.getId().toString(), decision, c.getDisplayHash(),
                step.getMethod().name());
        step.setSignature(req.jws());

        if (decision.equals("REJECT")) {
            // An answered push is earned; a fingerprint step without a MOI verdict is not.
            settleStep(step, StepStatus.REJECTED, step.getMethod() == VerificationMethod.PUSH, c, null);
            finish(c, ChallengeStatus.REJECTED);
            return new ChallengeDecisionResponse("REJECTED", c.getStatus().name(), null, 0);
        }

        if (step.getMethod() == VerificationMethod.PUSH) {
            settleStep(step, StepStatus.APPROVED, true, c, null);
            advance(c);
            return new ChallengeDecisionResponse("APPROVED", c.getStatus().name(), currentMethod(c), 0);
        }

        CidFingerprintService.Capture capture = CidFingerprintService.capture(
                appKeys.decrypt(req.fingerprint() == null ? null : req.fingerprint().encryptedPayload()));
        UUID checkId = fingerprints.validate(capture, "challenge " + c.getId(), new CidFingerprintChecks.Context(
                CidFingerprintCheck.CHALLENGE, c.getId(), c.getCitizenId(), c.getTenantId()));
        CidCitizen citizen = citizens.findById(c.getCitizenId()).orElseThrow();
        String number = encryptor.decrypt(citizen.getNationalNumberEnc(), EnrollmentService.NUMBER_CONTEXT);
        // The step's transaction id ties the MOI call log to the provider's transaction.
        CidFingerprintService.Outcome outcome = fingerprints.match(step.getTransactionId(), c.getTenantId(), number,
                capture, "CID_CHALLENGE", checkId);
        step.setAttempts(step.getAttempts() + 1);

        if (outcome.match()) {
            settleStep(step, StepStatus.APPROVED, true, c, outcome);
            advance(c);
            return new ChallengeDecisionResponse("APPROVED", c.getStatus().name(), currentMethod(c), 0);
        }
        if (step.getAttempts() >= props.maxBiometricAttemptsOrDefault()) {
            // MOI gave verdicts, so the step is billed, like a non-matching verify.
            settleStep(step, StepStatus.FAILED, true, c, outcome);
            finish(c, ChallengeStatus.FAILED);
            return new ChallengeDecisionResponse("FAILED", c.getStatus().name(), null, 0);
        }
        step.setUpdatedAt(Instant.now());
        steps.save(step);
        return new ChallengeDecisionResponse("NO_MATCH", c.getStatus().name(), step.getMethod().name(),
                attemptsLeft(step));
    }

    // ----------------------------------------------------------------- jobs

    /** Challenges nobody finished in time: unearned steps are refunded. */
    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    @Transactional
    public int expirePending() {
        List<CidChallenge> expired = challenges.findByStatusAndExpiresAtBefore(ChallengeStatus.PENDING, Instant.now());
        expired.forEach(c -> finish(c, ChallengeStatus.EXPIRED));
        return expired.size();
    }

    /**
     * Ends every pending challenge of a citizen — used when they move to a new
     * phone (spec §4.5). Steps not decided are refunded and each provider gets
     * {@code challenge.cancelled} with the reason.
     */
    @Transactional
    public int cancelPending(UUID citizenId, String reason) {
        List<CidChallenge> pending = challenges.findByCitizenIdAndStatus(citizenId, ChallengeStatus.PENDING);
        pending.forEach(c -> finish(c, ChallengeStatus.CANCELLED, reason));
        return pending.size();
    }

    // -------------------------------------------------------------- helpers

    private void settleStep(CidChallengeStep step, StepStatus status, boolean earned, CidChallenge c,
                            CidFingerprintService.Outcome outcome) {
        Instant now = Instant.now();
        step.setStatus(status);
        step.setDecidedAt(now);
        step.setUpdatedAt(now);
        steps.save(step);
        Map<String, Object> request = Map.of("challenge", c.getId().toString(), "method", step.getMethod().name());
        if (earned) {
            billing.succeed(step.getTransactionId(),
                    outcome == null ? step.getId().toString() : outcome.response().providerRequestId(),
                    outcome == null ? 0 : outcome.response().latencyMs(),
                    request, Map.of("result", status.name()),
                    outcome == null ? null
                            : Map.of("verification", outcome.response().payload().getOrDefault("verification", Map.of())));
        } else {
            billing.release(c.getTenantId(), step.getTransactionId(), step.getUnitPriceMinor(),
                    ErrorCode.CONSENT_DECLINED, "Declined by the citizen", request);
        }
    }

    /** Moves to the next step, or approves the challenge after the last one. */
    private void advance(CidChallenge c) {
        Instant now = Instant.now();
        Optional<CidChallengeStep> next = steps.findByChallengeIdOrderByStepOrder(c.getId()).stream()
                .filter(s -> s.getStepOrder() == c.getCurrentStep() + 1)
                .findFirst();
        if (next.isPresent()) {
            CidChallengeStep step = next.get();
            step.setStatus(StepStatus.PENDING);
            step.setUpdatedAt(now);
            steps.save(step);
            c.setCurrentStep(step.getStepOrder());
            c.setUpdatedAt(now);
            challenges.save(c);
            notifyIfInApp(c, step.getMethod());
        } else {
            c.setStatus(ChallengeStatus.APPROVED);
            c.setDecidedAt(now);
            c.setUpdatedAt(now);
            challenges.save(c);
            webhooks.publish(c.getTenantId(), WebhookEvents.CHALLENGE_APPROVED, event(c));
        }
    }

    private void finish(CidChallenge c, ChallengeStatus status) {
        finish(c, status, null);
    }

    /** Ends the challenge; steps not decided are refunded. */
    private void finish(CidChallenge c, ChallengeStatus status, String reason) {
        Instant now = Instant.now();
        ErrorCode refundCode = switch (status) {
            case EXPIRED -> ErrorCode.CHALLENGE_EXPIRED;
            case CANCELLED -> ErrorCode.CHALLENGE_CANCELLED;
            default -> ErrorCode.CONSENT_DECLINED;
        };
        for (CidChallengeStep s : steps.findByChallengeIdOrderByStepOrder(c.getId())) {
            if (s.getStatus() == StepStatus.PENDING || s.getStatus() == StepStatus.WAITING) {
                s.setStatus(status == ChallengeStatus.EXPIRED && s.getStatus() == StepStatus.PENDING
                        ? StepStatus.EXPIRED : StepStatus.SKIPPED);
                s.setUpdatedAt(now);
                steps.save(s);
                billing.release(c.getTenantId(), s.getTransactionId(), s.getUnitPriceMinor(), refundCode,
                        "Step not reached: challenge " + status.name().toLowerCase(Locale.ROOT),
                        Map.of("challenge", c.getId().toString(), "method", s.getMethod().name()));
            }
        }
        c.setStatus(status);
        c.setDecidedAt(now);
        c.setUpdatedAt(now);
        challenges.save(c);
        Map<String, Object> data = event(c);
        if (reason != null) data.put("reason", reason);
        webhooks.publish(c.getTenantId(), switch (status) {
            case REJECTED -> WebhookEvents.CHALLENGE_REJECTED;
            case FAILED -> WebhookEvents.CHALLENGE_FAILED;
            case CANCELLED -> WebhookEvents.CHALLENGE_CANCELLED;
            default -> WebhookEvents.CHALLENGE_EXPIRED;
        }, data);
    }

    /** Webhook data: ids and statuses only. */
    private Map<String, Object> event(CidChallenge c) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("challengeId", c.getId().toString());
        data.put("status", c.getStatus().name());
        data.put("actionType", c.getActionType().name());
        data.put("reference", c.getProviderReference());
        data.put("steps", steps.findByChallengeIdOrderByStepOrder(c.getId()).stream()
                .map(s -> Map.of("order", s.getStepOrder(), "method", s.getMethod().name(), "status", s.getStatus().name()))
                .toList());
        return data;
    }

    private void notifyIfInApp(CidChallenge c, VerificationMethod method) {
        if (method == VerificationMethod.OTP) return;   // the citizen reads a code; nothing to push
        devices.findByCitizenIdAndStatus(c.getCitizenId(), DeviceStatus.ACTIVE)
                .ifPresent(d -> push.send(d, "CHALLENGE", c.getId()));
    }

    private static void requirePending(CidChallenge c) {
        if (c.getStatus() != ChallengeStatus.PENDING) {
            throw new ApplicationException(ErrorCode.CONFLICT, "This request is no longer waiting for an answer.");
        }
        if (c.getExpiresAt().isBefore(Instant.now())) {
            throw new ApplicationException(ErrorCode.CHALLENGE_EXPIRED, ErrorCode.CHALLENGE_EXPIRED.defaultMessage());
        }
    }

    private CidChallengeStep currentStep(CidChallenge c) {
        return steps.findByChallengeIdOrderByStepOrder(c.getId()).stream()
                .filter(s -> s.getStepOrder() == c.getCurrentStep())
                .findFirst().orElseThrow();
    }

    private String currentMethod(CidChallenge c) {
        return c.getStatus() == ChallengeStatus.PENDING ? currentStep(c).getMethod().name() : null;
    }

    private int attemptsLeft(CidChallengeStep step) {
        return step.getMethod() == VerificationMethod.BIOMETRIC
                ? Math.max(0, props.maxBiometricAttemptsOrDefault() - step.getAttempts()) : 0;
    }

    private CidChallenge own(CidPrincipal principal, UUID challengeId) {
        return challenges.findByIdAndCitizenId(challengeId, principal.citizenId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Request not found"));
    }

    private ChallengeResponse response(CidChallenge c) {
        return new ChallengeResponse(c.getId(), c.getStatus().name(), c.getActionType().name(),
                c.getProviderReference(), c.getRequestedMethod() == null ? null : c.getRequestedMethod().name(),
                c.isPolicyRaised(), steps.findByChallengeIdOrderByStepOrder(c.getId()).stream()
                .map(ChallengeService::stepView).toList(), c.getExpiresAt(), c.getDecidedAt());
    }

    private static ChallengeResponse.Step stepView(CidChallengeStep s) {
        return new ChallengeResponse.Step(s.getStepOrder(), s.getMethod().name(), s.getStatus().name(),
                s.getDecidedAt(), s.getSignature());
    }

    /** "What you see is what you sign": id, provider, action and every display field, in a fixed order. */
    private static String displayHash(CidChallenge c, String providerName) {
        Map<String, String> d = c.getDisplayPayload();
        StringBuilder text = new StringBuilder("cid-challenge/v1\n").append(c.getId()).append('\n')
                .append(providerName).append('\n').append(c.getActionType().name());
        for (String field : List.of("amount", "currency", "recipientName", "recipientAccount", "note")) {
            text.append('\n').append(d.getOrDefault(field, ""));
        }
        return EnrollmentService.sha256Hex(text.toString());
    }

    private static Map<String, String> display(Object raw) {
        if (raw == null) return Map.of();
        if (!(raw instanceof Map<?, ?> map)) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "display must be an object");
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : map.entrySet()) {
            String key = String.valueOf(e.getKey());
            if (!DISPLAY_FIELDS.contains(key)) {
                throw new ApplicationException(ErrorCode.VALIDATION_FAILED,
                        "display may hold only " + new TreeSet<>(DISPLAY_FIELDS));
            }
            String value = e.getValue() == null ? "" : e.getValue().toString();
            if (value.length() > MAX_DISPLAY_VALUE) {
                throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "display." + key + " is too long");
            }
            out.put(key, value);
        }
        return out;
    }

    private static <E extends Enum<E>> E parse(Class<E> type, Object raw, String field, boolean optional) {
        if (raw == null && optional) return null;
        try {
            return Enum.valueOf(type, String.valueOf(raw).trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED,
                    field + " must be one of " + Arrays.toString(type.getEnumConstants()));
        }
    }

    private String providerName(UUID tenantId) {
        return tenants.findById(tenantId).map(Tenant::getLegalName).orElse("");
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }
}
