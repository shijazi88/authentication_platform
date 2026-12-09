package com.middleware.platform.citizenid.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.middleware.platform.citizenid.config.CidConsentProperties;
import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.citizenid.domain.*;
import com.middleware.platform.citizenid.dto.*;
import com.middleware.platform.citizenid.notify.PushSender;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.repo.CidConsentRepository;
import com.middleware.platform.citizenid.repo.CidDeviceRepository;
import com.middleware.platform.citizenid.repo.CidOtpBindingRepository;
import com.middleware.platform.citizenid.security.CidPrincipal;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.middleware.platform.common.tenant.TenantContext;
import com.middleware.platform.gateway.projection.FieldProjector;
import com.middleware.platform.iam.domain.Tenant;
import com.middleware.platform.iam.repo.TenantRepository;
import com.middleware.platform.iam.service.PiiCryptoService;
import com.middleware.platform.subscription.dto.ResolvedEntitlement;
import com.middleware.platform.subscription.service.EntitlementService;
import com.middleware.platform.transactions.domain.Transaction;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.jwk.ECKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Consent from a citizen to a service provider (spec §4.2) — any sector: banks,
 * telecom operators, insurers, government services. The provider's wallet is
 * held when it asks; the citizen approves in the app with a fresh fingerprint
 * matched at MOI; the provider then gets the MOI identity, projected by its
 * plan, plus a one-time QR for the built-in authenticator. Declined, failed,
 * expired and cancelled consents are refunded.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConsentService {

    static final String OP_CONSENT = "consent_open";
    static final String IDENTITY_CONTEXT = "cid_consents.identity";
    private static final int MAX_FIELDS = 20;
    private static final Duration DECISION_MAX_AGE = Duration.ofMinutes(5);

    private final CidConsentRepository consents;
    private final CidCitizenRepository citizens;
    private final CidDeviceRepository devices;
    private final CidOtpBindingRepository bindingRepository;
    private final TenantRepository tenants;
    private final EntitlementService entitlements;
    private final PiiCryptoService providerCrypto;
    private final CidAppKeyService appKeys;
    private final EnvelopeEncryptor encryptor;
    private final PepperedHasher hasher;
    private final CidFingerprintService fingerprints;
    private final FieldProjector projector;
    private final OtpBindingService bindings;
    private final CidBilling billing;
    private final PushSender push;
    private final ObjectMapper objectMapper;
    private final CidConsentProperties props;

    // ------------------------------------------------------ provider side

    @Transactional
    public ConsentCreatedResponse create(TenantContext.TenantInfo tenant, EncryptedBody body) {
        Map<String, Object> req = providerCrypto.decrypt(OtpBindingService.requireJwe(body), tenant.tenantId());
        String number = NationalNumbers.canonical(str(req.get("nationalNumber")));
        ConsentPurpose purpose = purpose(req.get("purpose"));
        String reference = reference(req.get("reference"));
        List<String> requestedFields = fields(req.get("requestedFields"));
        ResolvedEntitlement entitlement = billing.check(tenant, OP_CONSENT);

        CidCitizen citizen = activeCitizen(number);
        Instant now = Instant.now();
        if (consents.existsByTenantIdAndCitizenIdAndStatusAndExpiresAtAfter(
                tenant.tenantId(), citizen.getId(), ConsentStatus.PENDING, now)) {
            throw new ApplicationException(ErrorCode.CONSENT_ALREADY_PENDING,
                    ErrorCode.CONSENT_ALREADY_PENDING.defaultMessage());
        }

        Transaction tx = billing.hold(tenant, OP_CONSENT, entitlement);
        CidConsent consent = consents.save(CidConsent.builder()
                .tenantId(tenant.tenantId())
                .credentialId(tenant.credentialId())
                .citizenId(citizen.getId())
                .purpose(purpose)
                .providerReference(reference)
                .requestedFields(requestedFields)
                .displayHash("")
                .status(ConsentStatus.PENDING)
                .transactionId(tx.getId())
                .unitPriceMinor(entitlement.unitPriceMinor())
                .currency(entitlement.currency())
                .expiresAt(now.plus(Duration.ofMinutes(props.ttlMinutesOrDefault())))
                .createdAt(now)
                .updatedAt(now)
                .build());
        consent.setDisplayHash(displayHash(consent, providerName(consent.getTenantId())));

        devices.findByCitizenIdAndStatus(citizen.getId(), DeviceStatus.ACTIVE)
                .ifPresent(d -> push.send(d, "CONSENT", consent.getId()));
        return new ConsentCreatedResponse(consent.getId(), consent.getStatus().name(), consent.getExpiresAt());
    }

    @Transactional(readOnly = true)
    public ConsentResponse get(UUID tenantId, UUID consentId) {
        CidConsent c = consents.findByIdAndTenantId(consentId, tenantId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Consent not found"));
        Map<String, Object> identity = c.getIdentityEnc() == null ? null : readIdentity(c);
        ConsentResponse.Evidence evidence = c.getApprovalSignature() == null ? null
                : new ConsentResponse.Evidence(c.getApprovalSignature(), c.getApprovalDeviceId());
        ConsentResponse.Authenticator authenticator = bindingRepository.findByConsentId(c.getId())
                .map(b -> {
                    String qr = bindings.qrPayload(b, tenants.findById(tenantId).orElseThrow());
                    return new ConsentResponse.Authenticator(b.getId(), b.getStatus().name(), qr,
                            qr == null ? null : b.getTokenExpiresAt());
                })
                .orElse(null);
        return new ConsentResponse(c.getId(), c.getStatus().name(), c.getPurpose().name(), c.getProviderReference(),
                c.getExpiresAt(), c.getDecidedAt(), c.getRejectReason(), c.getApprovalMethod(), evidence,
                c.getFieldsReleased(), identity, authenticator);
    }

    @Transactional
    public ConsentResponse cancel(UUID tenantId, UUID consentId) {
        CidConsent c = consents.findByIdAndTenantId(consentId, tenantId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Consent not found"));
        if (c.getStatus() != ConsentStatus.PENDING) {
            throw new ApplicationException(ErrorCode.CONFLICT, "Only a pending consent can be cancelled");
        }
        close(c, ConsentStatus.CANCELLED, null, ErrorCode.CONFLICT, "Cancelled by the service provider");
        return get(tenantId, consentId);
    }

    // ----------------------------------------------------------- app side

    @Transactional(readOnly = true)
    public InboxResponse inbox(CidPrincipal principal) {
        List<InboxResponse.Item> items = consents.findByCitizenIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                        principal.citizenId(), ConsentStatus.PENDING, Instant.now()).stream()
                .map(c -> new InboxResponse.Item(c.getId(), providerName(c.getTenantId()),
                        c.getPurpose().name(), c.getExpiresAt()))
                .toList();
        return new InboxResponse(items);
    }

    @Transactional(readOnly = true)
    public AppConsentView view(CidPrincipal principal, UUID consentId) {
        CidConsent c = ownConsent(principal, consentId);
        return new AppConsentView(c.getId(), providerName(c.getTenantId()), c.getPurpose().name(),
                c.getRequestedFields() == null ? List.of() : c.getRequestedFields(), c.getStatus().name(),
                c.getExpiresAt(), c.getDisplayHash(), attemptsLeft(c));
    }

    /**
     * The citizen's answer, signed by the device. Approving needs a fresh
     * fingerprint; the MOI call is made outside a database transaction.
     */
    public ConsentDecisionResponse decide(CidPrincipal principal, UUID consentId, ConsentDecisionRequest req) {
        CidConsent c = ownConsent(principal, consentId);
        if (c.getStatus() != ConsentStatus.PENDING) {
            throw new ApplicationException(ErrorCode.CONFLICT, "This request is no longer waiting for your answer.");
        }
        if (c.getExpiresAt().isBefore(Instant.now())) {
            throw new ApplicationException(ErrorCode.CHALLENGE_EXPIRED, "This request has expired.");
        }
        String decision = Optional.ofNullable(req.decision()).map(s -> s.trim().toUpperCase(Locale.ROOT)).orElse("");
        if (!decision.equals("APPROVE") && !decision.equals("REJECT")) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "decision must be APPROVE or REJECT");
        }
        CidDevice device = devices.findById(principal.deviceId()).orElseThrow();
        verifyDecision(req.jws(), device, c, decision);
        c.setApprovalSignature(req.jws());
        c.setApprovalDeviceId(device.getId());

        if (decision.equals("REJECT")) {
            close(c, ConsentStatus.REJECTED, "CITIZEN_DECLINED", ErrorCode.CONSENT_DECLINED, "Declined by the citizen");
            return new ConsentDecisionResponse("REJECTED", c.getStatus().name(), attemptsLeft(c));
        }

        CidFingerprintService.Capture capture = CidFingerprintService.capture(
                appKeys.decrypt(req.fingerprint() == null ? null : req.fingerprint().encryptedPayload()));
        fingerprints.validate(capture, "consent " + c.getId());
        CidCitizen citizen = citizens.findById(c.getCitizenId()).orElseThrow();
        String number = encryptor.decrypt(citizen.getNationalNumberEnc(), EnrollmentService.NUMBER_CONTEXT);
        // The consent's transaction id ties the MOI call log to the provider's transaction.
        CidFingerprintService.Outcome outcome = fingerprints.match(c.getTransactionId(), c.getTenantId(), number,
                capture, "CID_CONSENT");

        c.setBiometricAttempts(c.getBiometricAttempts() + 1);
        if (!outcome.match()) {
            if (c.getBiometricAttempts() >= props.maxBiometricAttemptsOrDefault()) {
                close(c, ConsentStatus.REJECTED, "BIOMETRIC_FAILED", ErrorCode.CONSENT_DECLINED,
                        "Fingerprint did not match after " + c.getBiometricAttempts() + " attempts");
                return new ConsentDecisionResponse("REJECTED", c.getStatus().name(), 0);
            }
            c.setUpdatedAt(Instant.now());
            consents.save(c);
            return new ConsentDecisionResponse("NO_MATCH", c.getStatus().name(), attemptsLeft(c));
        }

        approve(c, outcome);
        return new ConsentDecisionResponse("APPROVED", c.getStatus().name(), attemptsLeft(c));
    }

    // ----------------------------------------------------------------- jobs

    /** Expired consents are closed and refunded. */
    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    @Transactional
    public int expirePending() {
        List<CidConsent> expired = consents.findByStatusAndExpiresAtBefore(ConsentStatus.PENDING, Instant.now());
        expired.forEach(c -> close(c, ConsentStatus.EXPIRED, null, ErrorCode.CHALLENGE_EXPIRED,
                "The citizen did not answer in time"));
        return expired.size();
    }

    /** The approved identity is held only for a short window, then deleted. */
    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    @Transactional
    public int purgeIdentities() {
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(props.identityWindowMinutesOrDefault()));
        List<CidConsent> due = consents.findByIdentityEncIsNotNullAndDecidedAtBefore(cutoff);
        Instant now = Instant.now();
        due.forEach(c -> {
            c.setIdentityEnc(null);
            c.setIdentityPurgedAt(now);
        });
        return due.size();
    }

    // -------------------------------------------------------------- helpers

    private void approve(CidConsent c, CidFingerprintService.Outcome outcome) {
        Set<String> visible;
        try {
            visible = entitlements.resolve(c.getTenantId(), CidBilling.SERVICE, OP_CONSENT).visibleFieldPaths();
        } catch (ApplicationException planChanged) {
            visible = Set.of();   // only the verdict is released
        }
        Set<String> released = new TreeSet<>(visible);
        if (c.getRequestedFields() != null && !c.getRequestedFields().isEmpty()) {
            released.retainAll(c.getRequestedFields());
        }
        Map<String, Object> identity = projector.project(outcome.response().payload(), released);

        Instant now = Instant.now();
        c.setStatus(ConsentStatus.APPROVED);
        c.setApprovalMethod("FINGERPRINT");
        c.setFieldsReleased(List.copyOf(released));
        c.setIdentityEnc(encryptor.encrypt(json(identity), IDENTITY_CONTEXT));
        c.setDecidedAt(now);
        c.setUpdatedAt(now);
        consents.save(c);
        bindings.issue(c);
        billing.succeed(c.getTransactionId(), outcome.response().providerRequestId(), outcome.response().latencyMs(),
                Map.of("purpose", c.getPurpose().name()), Map.of("status", "APPROVED"),
                Map.of("verification", outcome.response().payload().getOrDefault("verification", Map.of())));
    }

    /** Closes a pending consent without approval and refunds the provider. */
    private void close(CidConsent c, ConsentStatus status, String reason, ErrorCode code, String message) {
        Instant now = Instant.now();
        c.setStatus(status);
        c.setRejectReason(reason);
        c.setDecidedAt(now);
        c.setUpdatedAt(now);
        consents.save(c);
        billing.release(c.getTenantId(), c.getTransactionId(), c.getUnitPriceMinor(), code, message,
                Map.of("purpose", c.getPurpose().name()));
    }

    /**
     * The decision JWS must be ES256 by this device, and name this consent, the same
     * decision and the same display hash; it must be recent.
     */
    private static void verifyDecision(String compact, CidDevice device, CidConsent c, String decision) {
        try {
            JWSObject jws = JWSObject.parse(compact);
            if (!JWSAlgorithm.ES256.equals(jws.getHeader().getAlgorithm())
                    || !jws.verify(new ECDSAVerifier(ECKey.parse(device.getPublicKeyJwk())))) {
                throw new ApplicationException(ErrorCode.UNAUTHENTICATED, "Invalid decision signature");
            }
            Map<String, Object> p = jws.getPayload().toJSONObject();
            boolean matches = "cid-decision".equals(p.get("typ"))
                    && c.getId().toString().equals(p.get("id"))
                    && decision.equals(p.get("decision"))
                    && c.getDisplayHash().equals(p.get("displayHash"))
                    && p.get("iat") instanceof Number iat
                    && Duration.between(Instant.ofEpochSecond(iat.longValue()), Instant.now()).abs()
                            .compareTo(DECISION_MAX_AGE) <= 0;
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

    /** "What you see is what you sign": consent id, provider, purpose and fields. */
    private static String displayHash(CidConsent c, String providerName) {
        String fields = c.getRequestedFields() == null ? "" : String.join(",", c.getRequestedFields());
        return EnrollmentService.sha256Hex("cid-consent/v1\n" + c.getId() + "\n" + providerName + "\n"
                + c.getPurpose().name() + "\n" + fields);
    }

    private CidCitizen activeCitizen(String number) {
        CidCitizen citizen = citizens.findByNationalNumberHash(hasher.hash(number))
                .orElseThrow(() -> new ApplicationException(ErrorCode.CITIZEN_NOT_ENROLLED,
                        ErrorCode.CITIZEN_NOT_ENROLLED.defaultMessage()));
        return switch (citizen.getStatus()) {
            case ACTIVE -> citizen;
            case SUSPENDED, REVOKED -> throw new ApplicationException(ErrorCode.CITIZEN_SUSPENDED,
                    ErrorCode.CITIZEN_SUSPENDED.defaultMessage());
            default -> throw new ApplicationException(ErrorCode.CITIZEN_NOT_ENROLLED,
                    ErrorCode.CITIZEN_NOT_ENROLLED.defaultMessage());
        };
    }

    private CidConsent ownConsent(CidPrincipal principal, UUID consentId) {
        return consents.findByIdAndCitizenId(consentId, principal.citizenId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Request not found"));
    }

    private int attemptsLeft(CidConsent c) {
        return Math.max(0, props.maxBiometricAttemptsOrDefault() - c.getBiometricAttempts());
    }

    private String providerName(UUID tenantId) {
        return tenants.findById(tenantId).map(Tenant::getLegalName).orElse("");
    }

    private Map<String, Object> readIdentity(CidConsent c) {
        try {
            return objectMapper.readValue(encryptor.decrypt(c.getIdentityEnc(), IDENTITY_CONTEXT),
                    new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Cannot read the consent identity", e);
        }
    }

    private String json(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static ConsentPurpose purpose(Object raw) {
        try {
            return ConsentPurpose.valueOf(String.valueOf(raw).trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED,
                    "purpose must be one of " + Arrays.toString(ConsentPurpose.values()));
        }
    }

    private static String reference(Object raw) {
        String ref = str(raw);
        if (ref != null && ref.length() > 64) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "reference must be at most 64 characters");
        }
        return ref;
    }

    private static List<String> fields(Object raw) {
        if (raw == null) return List.of();
        if (!(raw instanceof List<?> list) || list.size() > MAX_FIELDS
                || !list.stream().allMatch(f -> f instanceof String s && !s.isBlank() && s.length() <= 128)) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED,
                    "requestedFields must be a list of up to " + MAX_FIELDS + " field paths");
        }
        return list.stream().map(Object::toString).toList();
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }
}
