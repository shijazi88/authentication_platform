package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.config.CidConsentProperties;
import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.citizenid.crypto.Totp;
import com.middleware.platform.citizenid.domain.*;
import com.middleware.platform.citizenid.dto.ClaimBindingResponse;
import com.middleware.platform.citizenid.dto.EncryptedBody;
import com.middleware.platform.citizenid.dto.OtpVerifyResponse;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.repo.CidDeviceRepository;
import com.middleware.platform.citizenid.repo.CidOtpBindingRepository;
import com.middleware.platform.citizenid.security.CidPrincipal;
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
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.ECDHEncrypter;
import com.nimbusds.jose.jwk.ECKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * The built-in authenticator (spec §4.3): the provider shows a QR holding a
 * one-time token; the app claims it and receives the TOTP secret encrypted to
 * its own key, so the provider never sees the secret. Codes are then checked
 * here for the provider and billed only when accepted.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OtpBindingService {

    static final String OP_OTP = "auth_otp";
    static final String SECRET_CONTEXT = "cid_otp_bindings.secret";
    static final String TOKEN_CONTEXT = "cid_otp_bindings.token";
    private static final Set<BindingStatus> USABLE = EnumSet.of(BindingStatus.CLAIMED, BindingStatus.ACTIVE, BindingStatus.LOCKED);
    private static final Set<BindingStatus> NOT_REVOKED = EnumSet.complementOf(EnumSet.of(BindingStatus.REVOKED));

    private final CidOtpBindingRepository bindings;
    private final CidCitizenRepository citizens;
    private final CidDeviceRepository devices;
    private final TenantRepository tenants;
    private final EnvelopeEncryptor encryptor;
    private final PepperedHasher hasher;
    private final PiiCryptoService providerCrypto;
    private final CidBilling billing;
    private final ChallengeService challenges;
    private final WebhookService webhooks;
    private final CidConsentProperties props;
    private final SecureRandom random = new SecureRandom();

    /** Called when a consent is approved. */
    @Transactional
    public CidOtpBinding issue(CidConsent consent) {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        Instant now = Instant.now();
        return bindings.save(CidOtpBinding.builder()
                .tenantId(consent.getTenantId())
                .citizenId(consent.getCitizenId())
                .consentId(consent.getId())
                .bindingTokenHash(EnrollmentService.sha256Hex(token))
                .bindingTokenEnc(encryptor.encrypt(token, TOKEN_CONTEXT))
                .tokenExpiresAt(now.plus(Duration.ofMinutes(props.bindingTokenMinutesOrDefault())))
                .status(BindingStatus.ISSUED)
                .createdAt(now)
                .updatedAt(now)
                .build());
    }

    /** {@code yemenid://bind?t=…&p=…} while the token can still be claimed, otherwise null. */
    public String qrPayload(CidOtpBinding binding, Tenant provider) {
        if (binding.getStatus() != BindingStatus.ISSUED || binding.getBindingTokenEnc() == null
                || binding.getTokenExpiresAt().isBefore(Instant.now())) {
            return null;
        }
        String token = encryptor.decrypt(binding.getBindingTokenEnc(), TOKEN_CONTEXT);
        return "yemenid://bind?t=" + token + "&p=" + URLEncoder.encode(provider.getCode(), StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------ app side

    @Transactional
    public ClaimBindingResponse claim(CidPrincipal principal, String token) {
        CidOtpBinding binding = bindings.findByBindingTokenHash(EnrollmentService.sha256Hex(token))
                .filter(b -> b.getStatus() == BindingStatus.ISSUED)
                .filter(b -> b.getTokenExpiresAt().isAfter(Instant.now()))
                .filter(b -> b.getCitizenId().equals(principal.citizenId()))
                .orElseThrow(() -> new ApplicationException(ErrorCode.BINDING_TOKEN_EXPIRED,
                        ErrorCode.BINDING_TOKEN_EXPIRED.defaultMessage()));
        CidDevice device = devices.findById(principal.deviceId()).orElseThrow();
        Instant now = Instant.now();

        // A new authenticator for this provider replaces any older one.
        for (CidOtpBinding old : bindings.findByTenantIdAndCitizenIdAndStatusIn(
                binding.getTenantId(), binding.getCitizenId(), NOT_REVOKED)) {
            if (!old.getId().equals(binding.getId())) {
                old.setStatus(BindingStatus.REVOKED);
                old.setBindingTokenEnc(null);
                old.setUpdatedAt(now);
            }
        }

        byte[] secret = Totp.newSecret();
        binding.setSecretEnc(encryptor.encrypt(Base64.getEncoder().encodeToString(secret), SECRET_CONTEXT));
        binding.setDeviceId(device.getId());
        binding.setStatus(BindingStatus.CLAIMED);
        binding.setTokenClaimedAt(now);
        binding.setBindingTokenEnc(null);
        binding.setUpdatedAt(now);

        Tenant provider = tenants.findById(binding.getTenantId()).orElseThrow();
        return new ClaimBindingResponse(binding.getId(), provider.getLegalName(),
                encryptToDevice(device, Totp.base32(secret)), Totp.ALGORITHM, Totp.DIGITS, Totp.PERIOD_SECONDS);
    }

    // ------------------------------------------------------- provider side

    /**
     * Checks a 6-digit code for the provider. Wrong codes are free; after
     * {@code otpLockAfter} in a row the authenticator locks for a while, after
     * {@code otpRevokeAfter} it is revoked. Failure counters are saved even
     * though the call ends in an error.
     *
     * <p>With a {@code challengeId} the code completes that challenge's OTP step and
     * the price held for the step is kept; without one, the code is billed on its own.
     */
    @Transactional(noRollbackFor = ApplicationException.class)
    public OtpVerifyResponse verify(TenantContext.TenantInfo tenant, EncryptedBody body) {
        Map<String, Object> req = providerCrypto.decrypt(requireJwe(body), tenant.tenantId());
        String number = NationalNumbers.canonical(str(req.get("nationalNumber")));
        String code = str(req.get("code"));
        UUID challengeId = uuid(req.get("challengeId"), "challengeId");
        ResolvedEntitlement entitlement = challengeId == null ? billing.check(tenant, OP_OTP) : null;

        CidCitizen citizen = citizens.findByNationalNumberHash(hasher.hash(number))
                .filter(c -> c.getStatus() == CitizenStatus.ACTIVE)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CITIZEN_NOT_ENROLLED,
                        ErrorCode.CITIZEN_NOT_ENROLLED.defaultMessage()));
        CidOtpBinding binding = bindings.findFirstByTenantIdAndCitizenIdAndStatusInOrderByCreatedAtDesc(
                        tenant.tenantId(), citizen.getId(), USABLE)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NO_ACTIVE_BINDING,
                        ErrorCode.NO_ACTIVE_BINDING.defaultMessage()));
        if (challengeId != null) {
            challenges.requireOtpStep(tenant.tenantId(), challengeId, citizen.getId());
        }

        Instant now = Instant.now();
        if (binding.getStatus() == BindingStatus.LOCKED) {
            if (binding.getLockedUntil() != null && binding.getLockedUntil().isAfter(now)) {
                throw new ApplicationException(ErrorCode.OTP_LOCKED, ErrorCode.OTP_LOCKED.defaultMessage());
            }
            binding.setStatus(binding.getLastUsedStep() == null ? BindingStatus.CLAIMED : BindingStatus.ACTIVE);
            binding.setLockedUntil(null);
        }

        byte[] secret = Base64.getDecoder().decode(encryptor.decrypt(binding.getSecretEnc(), SECRET_CONTEXT));
        long step = Totp.verify(secret, code, now, binding.getLastUsedStep());
        binding.setUpdatedAt(now);
        if (step < 0) {
            int failed = binding.getFailedAttempts() + 1;
            binding.setFailedAttempts(failed);
            if (failed >= props.otpRevokeAfterOrDefault()) {
                binding.setStatus(BindingStatus.REVOKED);
                webhooks.publish(tenant.tenantId(), WebhookEvents.OTP_BINDING_REVOKED, event(binding, "TOO_MANY_WRONG_CODES"));
            } else if (failed % props.otpLockAfterOrDefault() == 0) {
                binding.setStatus(BindingStatus.LOCKED);
                binding.setLockedUntil(now.plus(Duration.ofMinutes(props.otpLockMinutesOrDefault())));
                webhooks.publish(tenant.tenantId(), WebhookEvents.OTP_BINDING_LOCKED, event(binding, "TOO_MANY_WRONG_CODES"));
            }
            throw new ApplicationException(ErrorCode.OTP_INVALID, ErrorCode.OTP_INVALID.defaultMessage());
        }

        boolean firstCode = binding.getLastUsedStep() == null;
        binding.setStatus(BindingStatus.ACTIVE);
        binding.setLastUsedStep(step);
        binding.setFailedAttempts(0);
        if (firstCode) {
            webhooks.publish(tenant.tenantId(), WebhookEvents.OTP_BINDING_ACTIVATED, event(binding, null));
        }
        UUID transactionId;
        if (challengeId != null) {
            transactionId = challenges.completeOtpStep(tenant.tenantId(), challengeId, binding.getId());
        } else {
            Transaction tx = billing.hold(tenant, OP_OTP, entitlement);
            billing.succeed(tx.getId(), binding.getId().toString(), 0,
                    Map.of("operation", OP_OTP), Map.of("result", "VALID"), null);
            transactionId = tx.getId();
        }
        return new OtpVerifyResponse("VALID", binding.getId(), binding.getStatus().name(), transactionId);
    }

    /**
     * The customer removed this provider's codes from the Yemen ID app. The authenticator stops
     * working and the provider is told (webhook); a new consent and QR add it again. Idempotent.
     */
    @Transactional
    public void revokeByCitizen(CidPrincipal principal, UUID bindingId) {
        CidOtpBinding binding = bindings.findById(bindingId)
                .filter(b -> b.getCitizenId().equals(principal.citizenId()))
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Authenticator not found"));
        if (binding.getStatus() == BindingStatus.REVOKED) return;
        binding.setStatus(BindingStatus.REVOKED);
        binding.setBindingTokenEnc(null);
        binding.setUpdatedAt(Instant.now());
        webhooks.publish(binding.getTenantId(), WebhookEvents.OTP_BINDING_REVOKED, event(binding, "REMOVED_BY_CUSTOMER"));
    }

    @Transactional
    public void revoke(UUID tenantId, UUID bindingId) {
        CidOtpBinding binding = bindings.findByIdAndTenantId(bindingId, tenantId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Authenticator binding not found"));
        binding.setStatus(BindingStatus.REVOKED);
        binding.setBindingTokenEnc(null);
        binding.setUpdatedAt(Instant.now());
    }

    /**
     * Moves the citizen's authenticators to a new phone (spec §4.5): each usable
     * one gets a new secret, encrypted to the new device's key, so codes from the
     * old phone stop working at once. Status, lock and failure counters are kept;
     * a QR not claimed yet can still be claimed from the new phone.
     */
    @Transactional
    public List<ClaimBindingResponse> moveToDevice(UUID citizenId, CidDevice device) {
        Instant now = Instant.now();
        List<ClaimBindingResponse> moved = new ArrayList<>();
        for (CidOtpBinding binding : bindings.findByCitizenIdAndStatusIn(citizenId, USABLE)) {
            byte[] secret = Totp.newSecret();
            binding.setSecretEnc(encryptor.encrypt(Base64.getEncoder().encodeToString(secret), SECRET_CONTEXT));
            binding.setDeviceId(device.getId());
            binding.setUpdatedAt(now);
            String provider = tenants.findById(binding.getTenantId()).map(Tenant::getLegalName).orElse("");
            moved.add(new ClaimBindingResponse(binding.getId(), provider,
                    encryptToDevice(device, Totp.base32(secret)), Totp.ALGORITHM, Totp.DIGITS, Totp.PERIOD_SECONDS));
        }
        return moved;
    }

    // -------------------------------------------------------------- helpers

    private String encryptToDevice(CidDevice device, String base32Secret) {
        try {
            JWEObject jwe = new JWEObject(
                    new JWEHeader.Builder(JWEAlgorithm.ECDH_ES_A256KW, EncryptionMethod.A256GCM)
                            .keyID(device.getId().toString()).build(),
                    new Payload(Map.of("secret", base32Secret, "algorithm", Totp.ALGORITHM,
                            "digits", Totp.DIGITS, "period", Totp.PERIOD_SECONDS)));
            jwe.encrypt(new ECDHEncrypter(ECKey.parse(device.getPublicKeyJwk())));
            return jwe.serialize();
        } catch (Exception ex) {
            throw new IllegalStateException("Could not encrypt the authenticator secret to the device", ex);
        }
    }

    static String requireJwe(EncryptedBody body) {
        if (body == null || body.encryptedPayload() == null || body.encryptedPayload().isBlank()) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST,
                    "Encrypted payload is required; plaintext requests are not accepted");
        }
        return body.encryptedPayload();
    }

    /** Webhook data: ids and statuses only. */
    private static Map<String, Object> event(CidOtpBinding b, String reason) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bindingId", b.getId().toString());
        data.put("consentId", b.getConsentId().toString());
        data.put("status", b.getStatus().name());
        data.put("lockedUntil", b.getLockedUntil() == null ? null : b.getLockedUntil().toString());
        data.put("reason", reason);
        return data;
    }

    private static UUID uuid(Object raw, String field) {
        if (raw == null) return null;
        try {
            return UUID.fromString(raw.toString());
        } catch (IllegalArgumentException e) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, field + " must be a UUID");
        }
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }
}
