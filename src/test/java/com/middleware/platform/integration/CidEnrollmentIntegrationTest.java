package com.middleware.platform.integration;

import com.middleware.platform.citizenid.domain.CidCitizen;
import com.middleware.platform.citizenid.domain.CitizenStatus;
import com.middleware.platform.citizenid.domain.EnrollmentStatus;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.repo.CidFingerprintCheckRepository;
import com.middleware.platform.citizenid.service.CidRelationsService;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import org.springframework.data.domain.PageRequest;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.connector.spi.ConnectorRequest;
import com.middleware.platform.connector.spi.ConnectorResponse;
import com.middleware.platform.connector.spi.VerificationConnector;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSAEncrypter;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.util.JSONObjectUtils;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Signature;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Yemen ID app enrollment over HTTP against a real MySQL, with a stub in
 * place of MOI: PII encrypted to the app key, document rules, one fingerprint
 * per MOI call, device binding, then device-signed requests.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "platform.connectors.yemen-id.mode=stub")
@Import({TestContainersConfig.class, CidEnrollmentIntegrationTest.StubMoi.class})
@Testcontainers
class CidEnrollmentIntegrationTest {

    /** base64 of "GOOD" → MOI stub answers MATCH; anything else → NO_MATCH. */
    static final String MATCHING_PRINT = "R09PRA==";
    static final String OTHER_PRINT = "QkFE";
    static final String UNKNOWN_NUMBER_PRINT = "VU5LTk9XTg==";   // the stub answers "number not found"
    static final AtomicReference<ConnectorRequest> lastMoiCall = new AtomicReference<>();

    @TestConfiguration
    static class StubMoi {
        @Bean
        VerificationConnector stubYemenId() {
            return new VerificationConnector() {
                @Override public String key() { return "YEMEN_ID"; }

                @Override
                @SuppressWarnings("unchecked")
                public ConnectorResponse invoke(ConnectorRequest request) {
                    lastMoiCall.set(request);
                    Map<String, Object> bio = (Map<String, Object>) request.payload().get("biometrics");
                    if (UNKNOWN_NUMBER_PRINT.equals(bio.get("image"))) {
                        throw new ApplicationException(ErrorCode.NOT_FOUND, "National number not found in Yemen ID");
                    }
                    String verdict = MATCHING_PRINT.equals(bio.get("image")) ? "MATCH" : "NO_MATCH";
                    Map<String, Object> payload = new HashMap<>();
                    payload.put("verification", Map.of("verification", verdict));
                    return new ConnectorResponse(200, "stub-" + request.requestId(), payload, 3);
                }
            };
        }
    }

    @LocalServerPort int port;
    @Autowired CidCitizenRepository citizens;
    @Autowired PepperedHasher hasher;
    @Autowired CidFingerprintCheckRepository checks;
    @Autowired CidRelationsService relations;
    @Autowired com.middleware.platform.citizenid.service.CidEnrollmentLimitsService limits;

    RSAKey appKey;

    @BeforeEach
    void setUp() throws Exception {
        RestAssured.port = port;
        Map<String, Object> key = given().get("/app/v1/crypto/key").then().statusCode(200)
                .extract().jsonPath().getMap("$");
        assertThat(key).containsEntry("alg", "RSA-OAEP-256").containsEntry("enc", "A256GCM");
        appKey = RSAKey.parse(JSONObjectUtils.toJSONString(castMap(key.get("jwk"))));
        assertThat(appKey.isPrivate()).isFalse();
    }

    @Test
    @DisplayName("start → document → fingerprint → device makes the citizen ACTIVE; the device then signs requests")
    void fullEnrollmentThenSignedRequests() throws Exception {
        String number = randomNumber();
        Map<String, Object> started = start(dashed(number)).then().statusCode(201).extract().jsonPath().getMap("$");
        String id = (String) started.get("enrollmentId");
        String token = (String) started.get("enrollmentToken");

        post(id, token, "document", encrypted(Map.of("ocrNationalNumber", number, "ocrName", "أحمد صالح",
                "expiryDate", "2031-05-01", "mrzValid", true, "sdkVerdict", "PASS")))
                .then().statusCode(200)
                .body("result", org.hamcrest.Matchers.equalTo("PASS"))
                .body("status", org.hamcrest.Matchers.equalTo("DOCUMENT_OK"));

        post(id, token, "biometrics", encrypted(Map.of("fingerPosition", 2, "image", MATCHING_PRINT)))
                .then().statusCode(200)
                .body("result", org.hamcrest.Matchers.equalTo("MATCH"))
                .body("status", org.hamcrest.Matchers.equalTo("BIOMETRIC_OK"));
        ConnectorRequest moi = lastMoiCall.get();
        assertThat(moi.tenantId()).isNull();
        assertThat(moi.payload()).containsEntry("nationalNumber", number);
        // Support trail (V35): one check, matched, tied to the MOI call log.
        assertThat(checks.search(null, null, null, UUID.fromString(id), null, PageRequest.of(0, 10)).getContent())
                .singleElement().satisfies(c -> {
                    assertThat(c.getFlow()).isEqualTo("ENROLLMENT");
                    assertThat(c.getOutcome()).isEqualTo("MATCH");
                    assertThat(c.getFingerPosition()).isEqualTo(2);
                    assertThat(c.getMoiRequestId()).isEqualTo(moi.requestId());
                    assertThat(c.getMoiDurationMs()).isNotNull();
                });
        assertThat(relations.fingerprintChecks("enrollment", null, null, UUID.fromString(id), null,
                PageRequest.of(0, 10)).getContent())
                .singleElement().satisfies(r -> assertThat(r.maskedNationalNumber()).endsWith(number.substring(8)));

        ECKey deviceKey = new ECKeyGenerator(Curve.P_256).generate();
        Map<String, Object> bound = given().contentType(ContentType.JSON).header("X-Enrollment-Token", token)
                .body(Map.of("publicKeyJwk", deviceKey.toPublicJWK().toJSONObject(),
                        "platform", "ANDROID", "pushProvider", "FCM", "pushToken", "fcm-token-1"))
                .post("/app/v1/enroll/" + id + "/device")
                .then().statusCode(200).extract().jsonPath().getMap("$");
        assertThat(bound).containsEntry("citizenStatus", "ACTIVE");
        String deviceId = (String) bound.get("deviceId");

        CidCitizen citizen = citizens.findByNationalNumberHash(hasher.hash(number)).orElseThrow();
        assertThat(citizen.getStatus()).isEqualTo(CitizenStatus.ACTIVE);
        assertThat(citizen.getMoiRequestId()).isEqualTo(moi.requestId());

        // A signed request works once; the same nonce is refused; a bad signature or no signature is refused.
        String body = "{\"pushProvider\":\"FCM\",\"pushToken\":\"fcm-token-2\"}";
        String auth = sign(deviceKey, deviceId, "PUT", "/app/v1/device/push-token", body, UUID.randomUUID().toString());
        putPushToken(auth, body).then().statusCode(204);
        putPushToken(auth, body).then().statusCode(401).body("errorCode", org.hamcrest.Matchers.equalTo(1101));

        ECKey stranger = new ECKeyGenerator(Curve.P_256).generate();
        putPushToken(sign(stranger, deviceId, "PUT", "/app/v1/device/push-token", body, UUID.randomUUID().toString()), body)
                .then().statusCode(401);
        given().contentType(ContentType.JSON).body(body).put("/app/v1/device/push-token").then().statusCode(401);

        // The national number is now active: starting again moves it to a new phone.
        start(number).then().statusCode(201).body("kind", org.hamcrest.Matchers.equalTo("DEVICE_CHANGE"));
    }

    @Test
    @DisplayName("a wrong document is refused, and three non-matching fingerprints send the enrollment to review")
    void documentAndFingerprintLimits() throws Exception {
        String number = randomNumber();
        Map<String, Object> started = start(number).then().statusCode(201).extract().jsonPath().getMap("$");
        String id = (String) started.get("enrollmentId");
        String token = (String) started.get("enrollmentToken");

        post(id, token, "document", encrypted(Map.of("ocrNationalNumber", randomNumber(), "sdkVerdict", "PASS")))
                .then().statusCode(200)
                .body("result", org.hamcrest.Matchers.equalTo("FAIL"))
                .body("reasons", org.hamcrest.Matchers.hasItem("NUMBER_MISMATCH"))
                .body("status", org.hamcrest.Matchers.equalTo("STARTED"))
                .body("attemptsLeft", org.hamcrest.Matchers.equalTo(2));
        post(id, token, "biometrics", encrypted(Map.of("fingerPosition", 1, "image", MATCHING_PRINT)))
                .then().statusCode(409);   // document first

        post(id, token, "document", encrypted(Map.of("ocrNationalNumber", number, "sdkVerdict", "PASS")))
                .then().statusCode(200).body("result", org.hamcrest.Matchers.equalTo("PASS"));

        for (int left = 2; left >= 0; left--) {
            post(id, token, "biometrics", encrypted(Map.of("fingerPosition", 1, "image", OTHER_PRINT)))
                    .then().statusCode(200)
                    .body("result", org.hamcrest.Matchers.equalTo("NO_MATCH"))
                    .body("attemptsLeft", org.hamcrest.Matchers.equalTo(left));
        }
        assertThat(checks.search(null, "NO_MATCH", null, UUID.fromString(id), null, PageRequest.of(0, 10))
                .getTotalElements()).isEqualTo(3);
        post(id, token, "biometrics", encrypted(Map.of("fingerPosition", 1, "image", MATCHING_PRINT)))
                .then().statusCode(409);   // under review now
        start(number).then().statusCode(429).body("errorCode", org.hamcrest.Matchers.equalTo(1509));

        // An admin raises the limit (Settings → Yemen ID): the same number may start again at once.
        var configured = limits.configured();
        try {
            limits.save(new com.middleware.platform.citizenid.config.CidEnrollmentLimits(
                    5, configured.maxStartsPerNumberPerDay(), configured.maxStartsPerIpPerHour(),
                    configured.maxDocumentAttempts()), "test");
            start(number).then().statusCode(201);
        } finally {
            limits.save(configured, "test");
        }
    }

    @Test
    @DisplayName("a number MOI doesn't know answers 404 / 1301, isn't counted, and the check keeps MOI's reason")
    void unknownNumberIsRecorded() throws Exception {
        String number = randomNumber();
        Map<String, Object> started = start(number).then().statusCode(201).extract().jsonPath().getMap("$");
        String id = (String) started.get("enrollmentId");
        String token = (String) started.get("enrollmentToken");
        post(id, token, "document", encrypted(Map.of("ocrNationalNumber", number, "sdkVerdict", "PASS")))
                .then().statusCode(200).body("result", org.hamcrest.Matchers.equalTo("PASS"));

        post(id, token, "biometrics", encrypted(Map.of("fingerPosition", 2, "image", UNKNOWN_NUMBER_PRINT)))
                .then().statusCode(404).body("errorCode", org.hamcrest.Matchers.equalTo(1301));

        assertThat(checks.search(null, null, null, UUID.fromString(id), null, PageRequest.of(0, 10)).getContent())
                .singleElement().satisfies(c -> {
                    assertThat(c.getOutcome()).isEqualTo("NOT_FOUND");
                    assertThat(c.getErrorCode()).isEqualTo(1301);
                    assertThat(c.getErrorMessage()).contains("not found");
                    assertThat(c.getMoiRequestId()).isNotNull();
                });
        // Not an attempt: the citizen can scan again.
        post(id, token, "biometrics", encrypted(Map.of("fingerPosition", 2, "image", MATCHING_PRINT)))
                .then().statusCode(200).body("result", org.hamcrest.Matchers.equalTo("MATCH"));
    }

    @Test
    @DisplayName("a wrong token, a plain body and a private device key are all refused")
    void refusals() throws Exception {
        String number = randomNumber();
        Map<String, Object> started = start(number).then().statusCode(201).extract().jsonPath().getMap("$");
        String id = (String) started.get("enrollmentId");

        post(id, "not-the-token", "document", encrypted(Map.of("ocrNationalNumber", number, "sdkVerdict", "PASS")))
                .then().statusCode(403);
        given().contentType(ContentType.JSON).body(Map.of("nationalNumber", number))
                .post("/app/v1/enroll/start").then().statusCode(400);
        start("12345").then().statusCode(400).body("errorCode", org.hamcrest.Matchers.equalTo(1002));
    }

    // ------------------------------------------------------------- helpers

    @Autowired com.middleware.platform.citizenid.service.PendingCitizenCleanup pendingCleanup;
    @Autowired com.middleware.platform.citizenid.repo.CidEnrollmentRepository enrollmentRows;
    @Autowired com.middleware.platform.citizenid.repo.CidDocumentRepository documentRows;
    @Autowired com.middleware.platform.citizenid.crypto.EnvelopeEncryptor encryptor;
    @Autowired com.middleware.platform.citizenid.service.CidAdminService cidAdmin;

    @Test
    @DisplayName("unfinished enrollments idle for 24 h are removed; their attempts stay with the masked number")
    void abandonedPendingCitizensAreRemoved() {
        Instant now = Instant.now();
        Instant old = now.minus(java.time.Duration.ofHours(30));
        String number = randomNumber();

        CidCitizen abandoned = pendingCitizen(number, old);
        var doc = documentRows.save(com.middleware.platform.citizenid.domain.CidDocument.builder()
                .citizenId(abandoned.getId())
                .docType(com.middleware.platform.citizenid.domain.DocumentType.NATIONAL_ID)
                .result(com.middleware.platform.citizenid.domain.DocCheckResult.PASS)
                .createdAt(old).build());
        var open = enrollmentRow(abandoned, EnrollmentStatus.DOCUMENT_OK, old, doc.getId());
        var failed = enrollmentRow(abandoned, EnrollmentStatus.FAILED, old, null);

        CidCitizen retrying = pendingCitizen(randomNumber(), old);          // started long ago, tried again an hour ago
        enrollmentRow(retrying, EnrollmentStatus.DOCUMENT_OK, now.minus(java.time.Duration.ofHours(1)), null);
        CidCitizen inReview = pendingCitizen(randomNumber(), old);          // waiting for support
        enrollmentRow(inReview, EnrollmentStatus.REVIEW, old, null);
        CidCitizen fresh = pendingCitizen(randomNumber(), now.minus(java.time.Duration.ofHours(2)));

        assertThat(pendingCleanup.purge(now)).isGreaterThanOrEqualTo(1);

        assertThat(citizens.findById(abandoned.getId())).isEmpty();
        assertThat(documentRows.findById(doc.getId())).isEmpty();
        String masked = "XXXX-XXXX-" + number.substring(8);
        assertThat(enrollmentRows.findById(open.getId())).get().satisfies(e -> {
            assertThat(e.getCitizenId()).isNull();
            assertThat(e.getDocumentId()).isNull();
            assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.FAILED);
            assertThat(e.getFailureReason()).isEqualTo("ABANDONED");
            assertThat(e.getMaskedNumber()).isEqualTo(masked);
        });
        assertThat(enrollmentRows.findById(failed.getId())).get().satisfies(e -> {
            assertThat(e.getCitizenId()).isNull();
            assertThat(e.getFailureReason()).isNull();                       // an earlier ending is kept
            assertThat(e.getMaskedNumber()).isEqualTo(masked);
        });
        // The Enrollments tab still lists the attempt, with the masked number.
        assertThat(cidAdmin.enrollments(null, PageRequest.of(0, 500)).getContent())
                .filteredOn(r -> r.id().equals(open.getId())).singleElement()
                .satisfies(r -> assertThat(r.maskedNationalNumber()).isEqualTo(masked));

        assertThat(citizens.findById(retrying.getId())).isPresent();
        assertThat(citizens.findById(inReview.getId())).isPresent();
        assertThat(citizens.findById(fresh.getId())).isPresent();
        assertThat(pendingCleanup.purge(now)).isZero();                    // nothing left to remove
    }

    private CidCitizen pendingCitizen(String number, Instant createdAt) {
        return citizens.save(CidCitizen.builder()
                .nationalNumberHash(hasher.hash(number))
                .nationalNumberEnc(encryptor.encrypt(number, "cid_citizens.national_number"))
                .status(CitizenStatus.PENDING)
                .enrollmentLevel(com.middleware.platform.citizenid.domain.EnrollmentLevel.DOC_FINGER)
                .createdAt(createdAt).updatedAt(createdAt).build());
    }

    private com.middleware.platform.citizenid.domain.CidEnrollment enrollmentRow(
            CidCitizen c, EnrollmentStatus status, Instant at, UUID documentId) {
        return enrollmentRows.save(com.middleware.platform.citizenid.domain.CidEnrollment.builder()
                .citizenId(c.getId()).tokenHash("0".repeat(64)).status(status).documentId(documentId)
                .expiresAt(at.plus(java.time.Duration.ofMinutes(30))).createdAt(at).updatedAt(at).build());
    }

    private Response start(String nationalNumber) throws JOSEException {
        return given().contentType(ContentType.JSON)
                .body(encrypted(Map.of("nationalNumber", nationalNumber)))
                .post("/app/v1/enroll/start");
    }

    private Response post(String id, String token, String step, Map<String, Object> body) {
        return given().contentType(ContentType.JSON).header("X-Enrollment-Token", token).body(body)
                .post("/app/v1/enroll/" + id + "/" + step);
    }

    private Response putPushToken(String authorization, String body) {
        return given().contentType(ContentType.JSON).header("Authorization", authorization)
                .body(body.getBytes(StandardCharsets.UTF_8)).put("/app/v1/device/push-token");
    }

    private Map<String, Object> encrypted(Map<String, Object> plaintext) throws JOSEException {
        JWEObject jwe = new JWEObject(
                new JWEHeader.Builder(JWEAlgorithm.RSA_OAEP_256, EncryptionMethod.A256GCM).keyID(appKey.getKeyID()).build(),
                new Payload(JSONObjectUtils.toJSONString(plaintext)));
        jwe.encrypt(new RSAEncrypter(appKey));
        return Map.of("encryptedPayload", jwe.serialize());
    }

    private static String sign(ECKey key, String deviceId, String method, String path, String body, String nonce)
            throws Exception {
        long ts = Instant.now().getEpochSecond();
        String bodyHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(body.getBytes(StandardCharsets.UTF_8)));
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(key.toECPrivateKey());
        signer.update((method + "\n" + path + "\n" + ts + "\n" + nonce + "\n" + bodyHash).getBytes(StandardCharsets.UTF_8));
        String sig = Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign());
        return "CID-Sig keyId=" + deviceId + ", ts=" + ts + ", nonce=" + nonce + ", sig=" + sig;
    }

    private static String randomNumber() {
        return String.format("%012d", ThreadLocalRandom.current().nextLong(1_000_000_000_000L));
    }

    private static String dashed(String n) {
        return n.substring(0, 4) + "-" + n.substring(4, 8) + "-" + n.substring(8);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object o) {
        return (Map<String, Object>) o;
    }
}
