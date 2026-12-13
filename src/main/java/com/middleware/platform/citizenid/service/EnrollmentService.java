package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.domain.CidFingerprintCheck;

import com.middleware.platform.citizenid.config.CidEnrollmentProperties;
import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.citizenid.domain.*;
import com.middleware.platform.citizenid.dto.*;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.repo.CidDeviceRepository;
import com.middleware.platform.citizenid.repo.CidDocumentRepository;
import com.middleware.platform.citizenid.repo.CidEnrollmentRepository;
import com.middleware.platform.citizenid.security.AppAttestationVerifier;
import com.middleware.platform.citizenid.security.CidRateLimiter;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.middleware.platform.common.util.Ids;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Citizen enrollment in the Yemen ID app (spec §4.1): start → document →
 * one fingerprint matched at MOI → device key. Each step is authorised by
 * the enrollment token handed out at start.
 *
 * <p>The same steps move an active Yemen ID to a new phone (spec §4.5): a start
 * for an {@code ACTIVE} national number is a {@code DEVICE_CHANGE}, and binding
 * the new phone hands over to {@link DeviceChangeService}. A {@code REVOKED}
 * citizen enrolls again from scratch; a {@code SUSPENDED} one is refused.
 *
 * <p>Enrollment MOI calls are platform cost: they are not bank transactions,
 * so they are traced by {@code moi_request_id} in the MOI call log.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EnrollmentService {

    static final String NUMBER_CONTEXT = "cid_citizens.national_number";
    static final String OCR_NAME_CONTEXT = "cid_documents.ocr_name";
    static final String OCR_DOB_CONTEXT = "cid_documents.ocr_dob";
    static final String PUSH_TOKEN_CONTEXT = "cid_devices.push_token";

    private final CidCitizenRepository citizens;
    private final CidEnrollmentRepository enrollments;
    private final CidDocumentRepository documents;
    private final CidDeviceRepository devices;
    private final EnvelopeEncryptor encryptor;
    private final PepperedHasher hasher;
    private final CidAppKeyService appKeys;
    private final AppAttestationVerifier attestation;
    private final CidRateLimiter rateLimiter;
    private final CidEnrollmentProperties props;
    private final CidEnrollmentLimitsService limits;
    private final CidFingerprintService fingerprints;
    private final DeviceChangeService deviceChange;
    private final SecureRandom random = new SecureRandom();

    // ---------------------------------------------------------------- start

    @Transactional
    public EnrollmentStartResponse start(EncryptedBody body, String attestationToken, String clientIp) {
        attestation.verifyAppToken(attestationToken);
        rateLimiter.checkHourly("ip:" + clientIp, limits.current().maxStartsPerIpPerHour());

        Map<String, Object> pii = appKeys.decrypt(body == null ? null : body.encryptedPayload());
        String number = NationalNumbers.canonical(str(pii.get("nationalNumber")));
        String hash = hasher.hash(number);
        rateLimiter.checkDaily("nn:" + hash, limits.current().maxStartsPerNumberPerDay());

        Instant now = Instant.now();
        CidCitizen citizen = citizens.findByNationalNumberHash(hash).orElseGet(() -> citizens.save(CidCitizen.builder()
                .nationalNumberHash(hash)
                .nationalNumberEnc(encryptor.encrypt(number, NUMBER_CONTEXT))
                .status(CitizenStatus.PENDING)
                .enrollmentLevel(EnrollmentLevel.DOC_FINGER)
                .createdAt(now)
                .updatedAt(now)
                .build()));
        requireNotSuspended(citizen);
        // An active Yemen ID moves to this phone; a pending or revoked one enrolls (again).
        EnrollmentKind kind = citizen.getStatus() == CitizenStatus.ACTIVE
                ? EnrollmentKind.DEVICE_CHANGE : EnrollmentKind.ENROLLMENT;
        if (fingerprintAttemptsToday(citizen.getId()) >= limits.current().maxFingerprintAttemptsPerDay()) {
            throw new ApplicationException(ErrorCode.ENROLLMENT_ATTEMPTS_EXCEEDED,
                    ErrorCode.ENROLLMENT_ATTEMPTS_EXCEEDED.defaultMessage());
        }

        String token = newToken();
        CidEnrollment enrollment = enrollments.save(CidEnrollment.builder()
                .citizenId(citizen.getId())
                .kind(kind)
                .tokenHash(sha256Hex(token))
                .status(EnrollmentStatus.STARTED)
                .clientIp(clientIp)
                .expiresAt(now.plus(Duration.ofMinutes(props.ttlMinutesOrDefault())))
                .createdAt(now)
                .updatedAt(now)
                .build());
        if (kind == EnrollmentKind.DEVICE_CHANGE) {
            devices.findByCitizenIdAndStatus(citizen.getId(), DeviceStatus.ACTIVE)
                    .ifPresent(current -> deviceChange.started(current, enrollment.getId()));
        }
        return new EnrollmentStartResponse(enrollment.getId(), token, enrollment.getExpiresAt(), kind.name());
    }

    // ------------------------------------------------------------- document

    /**
     * Applies the platform's rules to the SDK's document result. The images stay
     * on the phone until a retention rule is agreed (spec §10).
     */
    @Transactional
    public DocumentCheckResponse submitDocument(UUID enrollmentId, String token, EncryptedBody body) {
        CidEnrollment e = load(enrollmentId, token);
        requireStatus(e, EnrollmentStatus.STARTED);
        Map<String, Object> doc = appKeys.decrypt(body == null ? null : body.encryptedPayload());
        CidCitizen citizen = citizens.findById(e.getCitizenId()).orElseThrow();

        String sdkVerdict = upper(str(doc.get("sdkVerdict")));
        if (!Set.of("PASS", "FAIL", "REVIEW").contains(sdkVerdict)) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "sdkVerdict must be PASS, FAIL or REVIEW");
        }
        LocalDate expiry = date(doc.get("expiryDate"));
        Boolean mrzValid = doc.get("mrzValid") instanceof Boolean b ? b : null;
        Integer tamperScore = doc.get("tamperScore") instanceof Number n ? n.intValue() : null;

        List<String> failures = new ArrayList<>();
        List<String> reviews = new ArrayList<>();
        String ocrHash = null;
        try {
            ocrHash = hasher.hash(NationalNumbers.canonical(str(doc.get("ocrNationalNumber"))));
            if (!ocrHash.equals(citizen.getNationalNumberHash())) failures.add("NUMBER_MISMATCH");
        } catch (ApplicationException unreadable) {
            failures.add("NUMBER_UNREADABLE");
        }
        if (expiry != null && expiry.isBefore(LocalDate.now(ZoneOffset.UTC))) failures.add("DOCUMENT_EXPIRED");
        if (Boolean.FALSE.equals(mrzValid)) failures.add("MRZ_INVALID");
        if ("FAIL".equals(sdkVerdict)) failures.add("SDK_REJECTED");
        if ("REVIEW".equals(sdkVerdict)) reviews.add("SDK_REVIEW");
        if (props.maxTamperScore() != null && tamperScore != null && tamperScore > props.maxTamperScore()) {
            reviews.add("TAMPER_SUSPECTED");
        }
        DocCheckResult result = !failures.isEmpty() ? DocCheckResult.FAIL
                : !reviews.isEmpty() ? DocCheckResult.REVIEW : DocCheckResult.PASS;

        Instant now = Instant.now();
        CidDocument saved = documents.save(CidDocument.builder()
                .citizenId(citizen.getId())
                .docType(DocumentType.NATIONAL_ID)
                .ocrNationalNumberHash(ocrHash)
                .ocrNameEnc(encryptor.encrypt(str(doc.get("ocrName")), OCR_NAME_CONTEXT))
                .ocrDobEnc(encryptor.encrypt(str(doc.get("ocrDob")), OCR_DOB_CONTEXT))
                .expiryDate(expiry)
                .mrzValid(mrzValid)
                .tamperScore(tamperScore)
                .result(result)
                .createdAt(now)
                .build());

        e.setDocumentAttempts(e.getDocumentAttempts() + 1);
        switch (result) {
            case PASS -> {
                e.setStatus(EnrollmentStatus.DOCUMENT_OK);
                e.setDocumentId(saved.getId());
            }
            case REVIEW -> {
                e.setStatus(EnrollmentStatus.REVIEW);
                e.setFailureReason(reviews.get(0));
            }
            case FAIL -> {
                if (e.getDocumentAttempts() >= limits.current().maxDocumentAttempts()) {
                    e.setStatus(EnrollmentStatus.FAILED);
                    e.setFailureReason("DOCUMENT_ATTEMPTS");
                }
            }
        }
        e.setUpdatedAt(now);
        citizen.setDocCheckResult(result);
        citizen.setUpdatedAt(now);

        List<String> reasons = new ArrayList<>(failures);
        reasons.addAll(reviews);
        int left = Math.max(0, limits.current().maxDocumentAttempts() - e.getDocumentAttempts());
        return new DocumentCheckResponse(result.name(), reasons, e.getStatus().name(), left);
    }

    // ---------------------------------------------------------- fingerprint

    /**
     * One finger, one MOI call. Not transactional on purpose: the MOI call can
     * take up to 91 s and must not hold a database connection.
     */
    public FingerprintCheckResponse submitFingerprint(UUID enrollmentId, String token, EncryptedBody body) {
        CidEnrollment e = load(enrollmentId, token);
        requireStatus(e, EnrollmentStatus.DOCUMENT_OK);
        CidFingerprintService.Capture capture = CidFingerprintService.capture(
                appKeys.decrypt(body == null ? null : body.encryptedPayload()));

        int max = limits.current().maxFingerprintAttemptsPerDay();
        long used = fingerprintAttemptsToday(e.getCitizenId());
        if (used >= max) {
            throw new ApplicationException(ErrorCode.ENROLLMENT_ATTEMPTS_EXCEEDED,
                    ErrorCode.ENROLLMENT_ATTEMPTS_EXCEEDED.defaultMessage());
        }
        String flow = e.getKind() == EnrollmentKind.DEVICE_CHANGE
                ? CidFingerprintCheck.DEVICE_CHANGE : CidFingerprintCheck.ENROLLMENT;
        UUID checkId = fingerprints.validate(capture, "enrollment " + e.getId(),
                new CidFingerprintChecks.Context(flow, e.getId(), e.getCitizenId(), null));

        CidCitizen citizen = citizens.findById(e.getCitizenId()).orElseThrow();
        requireNotSuspended(citizen);
        String number = encryptor.decrypt(citizen.getNationalNumberEnc(), NUMBER_CONTEXT);
        UUID requestId = Ids.uuidV7();
        String channel = e.getKind() == EnrollmentKind.DEVICE_CHANGE ? "CID_DEVICE_CHANGE" : "CID_ENROLLMENT";
        boolean match = fingerprints.match(requestId, null, number, capture, channel, checkId).match();
        e.setFingerprintAttempts(e.getFingerprintAttempts() + 1);
        if (match) {
            e.setStatus(EnrollmentStatus.BIOMETRIC_OK);
            e.setMoiRequestId(requestId);
        } else if (used + 1 >= max) {
            e.setStatus(EnrollmentStatus.REVIEW);
            e.setFailureReason("FINGERPRINT_ATTEMPTS");
        }
        e.setUpdatedAt(Instant.now());
        enrollments.save(e);
        return new FingerprintCheckResponse(match ? "MATCH" : "NO_MATCH", e.getStatus().name(),
                (int) Math.max(0, max - (used + 1)));
    }

    // --------------------------------------------------------------- device

    @Transactional
    public DeviceBoundResponse bindDevice(UUID enrollmentId, String token, BindDeviceRequest req) {
        CidEnrollment e = load(enrollmentId, token);
        requireStatus(e, EnrollmentStatus.BIOMETRIC_OK);
        ECKey key = deviceKey(req.publicKeyJwk());
        attestation.verifyKeyAttestation(req.platform(), key, req.keyAttestation());

        Instant now = Instant.now();
        CidCitizen citizen = citizens.findById(e.getCitizenId()).orElseThrow();
        requireNotSuspended(citizen);
        // Decided by the citizen's state now, not at start: two first enrollments
        // racing each other also end as a move to the later phone.
        boolean moving = citizen.getStatus() == CitizenStatus.ACTIVE;
        CidDevice old = devices.findByCitizenIdAndStatus(citizen.getId(), DeviceStatus.ACTIVE).map(d -> {
            d.setStatus(DeviceStatus.REPLACED);
            return devices.saveAndFlush(d);
        }).orElse(null);
        CidDevice device = devices.save(CidDevice.builder()
                .citizenId(citizen.getId())
                .publicKeyJwk(key.toPublicJWK().toJSONString())
                .keyAttestation(req.keyAttestation())
                .platform(req.platform())
                .pushProvider(req.pushProvider())
                .pushTokenEnc(encryptor.encrypt(req.pushToken(), PUSH_TOKEN_CONTEXT))
                .status(DeviceStatus.ACTIVE)
                .boundAt(now)
                .lastSeenAt(now)
                .build());

        citizen.setDocCheckResult(DocCheckResult.PASS);
        citizen.setMoiRequestId(e.getMoiRequestId());
        citizen.setUpdatedAt(now);
        if (!moving) {   // a move keeps the citizen's enrollment date and level
            citizen.setStatus(CitizenStatus.ACTIVE);
            citizen.setEnrollmentLevel(EnrollmentLevel.DOC_FINGER);
            citizen.setEnrolledAt(now);
        }

        e.setStatus(EnrollmentStatus.COMPLETED);
        e.setCompletedAt(now);
        e.setUpdatedAt(now);
        List<ClaimBindingResponse> authenticators = moving
                ? deviceChange.completed(citizen, device, old) : List.of();
        return new DeviceBoundResponse(device.getId(), citizen.getStatus().name(), e.getKind().name(),
                authenticators);
    }

    // -------------------------------------------------------------- helpers

    private CidEnrollment load(UUID id, String token) {
        CidEnrollment e = enrollments.findById(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Enrollment not found"));
        if (token == null || !MessageDigest.isEqual(
                sha256Hex(token).getBytes(StandardCharsets.US_ASCII),
                e.getTokenHash().getBytes(StandardCharsets.US_ASCII))) {
            throw new ApplicationException(ErrorCode.FORBIDDEN, "Invalid enrollment token");
        }
        if (e.getStatus() != EnrollmentStatus.COMPLETED && e.getExpiresAt().isBefore(Instant.now())) {
            throw new ApplicationException(ErrorCode.ENROLLMENT_EXPIRED, ErrorCode.ENROLLMENT_EXPIRED.defaultMessage());
        }
        return e;
    }

    private static void requireStatus(CidEnrollment e, EnrollmentStatus expected) {
        if (e.getStatus() == expected) return;
        String message = switch (e.getStatus()) {
            case REVIEW -> "This enrollment is being reviewed by our support team.";
            case FAILED -> "This enrollment could not be completed. Please start again.";
            case COMPLETED -> "This enrollment is already complete.";
            default -> "This enrollment step is not available yet.";
        };
        throw new ApplicationException(ErrorCode.CONFLICT, message);
    }

    private static void requireNotSuspended(CidCitizen citizen) {
        if (citizen.getStatus() == CitizenStatus.SUSPENDED) {
            throw new ApplicationException(ErrorCode.CITIZEN_SUSPENDED, ErrorCode.CITIZEN_SUSPENDED.defaultMessage());
        }
    }

    private long fingerprintAttemptsToday(UUID citizenId) {
        return enrollments.sumFingerprintAttemptsSince(citizenId, Instant.now().minus(Duration.ofDays(1)));
    }

    /** A P-256 public key only: a JWK carrying the private part is refused. */
    private static ECKey deviceKey(Map<String, Object> jwk) {
        try {
            if (JWK.parse(jwk) instanceof ECKey ec && Curve.P_256.equals(ec.getCurve()) && !ec.isPrivate()) {
                return ec;
            }
        } catch (java.text.ParseException ignored) {
            // falls through to the validation error
        }
        throw new ApplicationException(ErrorCode.VALIDATION_FAILED,
                "publicKeyJwk must be an EC P-256 public key without a private part");
    }

    private static LocalDate date(Object raw) {
        if (raw == null) return null;
        try {
            return LocalDate.parse(raw.toString());
        } catch (DateTimeParseException ex) {
            throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "expiryDate must be YYYY-MM-DD");
        }
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static String upper(String s) {
        return s == null ? null : s.trim().toUpperCase(Locale.ROOT);
    }
}
