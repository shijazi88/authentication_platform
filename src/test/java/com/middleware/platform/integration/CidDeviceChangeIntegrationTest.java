package com.middleware.platform.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.citizenid.crypto.Totp;
import com.middleware.platform.citizenid.domain.CidCitizen;
import com.middleware.platform.citizenid.domain.CidEnrollment;
import com.middleware.platform.citizenid.domain.EnrollmentStatus;
import com.middleware.platform.citizenid.domain.CitizenStatus;
import com.middleware.platform.citizenid.domain.EnrollmentKind;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.repo.CidEnrollmentRepository;
import com.middleware.platform.citizenid.service.CidAdminService;
import com.middleware.platform.connector.spi.ConnectorRequest;
import com.middleware.platform.connector.spi.ConnectorResponse;
import com.middleware.platform.connector.spi.VerificationConnector;
import com.middleware.platform.iam.domain.TenantStatus;
import com.middleware.platform.iam.dto.CreateCredentialRequest;
import com.middleware.platform.iam.dto.CreateTenantRequest;
import com.middleware.platform.iam.dto.CredentialResponse;
import com.middleware.platform.iam.service.TenantService;
import com.middleware.platform.subscription.dto.AddPlanEntitlementRequest;
import com.middleware.platform.subscription.dto.CreatePlanRequest;
import com.middleware.platform.subscription.dto.CreateSubscriptionRequest;
import com.middleware.platform.subscription.service.PlanService;
import com.middleware.platform.subscription.service.SubscriptionService;
import com.middleware.platform.wallet.domain.WalletEntrySource;
import com.middleware.platform.wallet.service.WalletService;
import com.middleware.platform.webhook.domain.WebhookDelivery;
import com.middleware.platform.webhook.domain.WebhookEndpoint;
import com.middleware.platform.webhook.repo.WebhookDeliveryRepository;
import com.middleware.platform.webhook.repo.WebhookEndpointRepository;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.ECDHDecrypter;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.RSAEncrypter;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.util.X509CertUtils;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.net.URI;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;

/**
 * Moving a Yemen ID to a new phone (spec §4.5) over HTTP against a real MySQL
 * with MOI stubbed: the old phone works until the move completes, then stops;
 * pending confirmations are cancelled and refunded; the authenticator gets a
 * new secret on the new phone; providers are told. Suspended citizens cannot
 * move; revoked ones enroll again from scratch.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "platform.connectors.yemen-id.mode=stub")
@Import({TestContainersConfig.class, CidDeviceChangeIntegrationTest.StubMoi.class})
@Testcontainers
class CidDeviceChangeIntegrationTest {

    static final long CONSENT = 25_000, OTP = 5_000, PUSH = 3_000, BIO = 20_000, PRELOAD = 200_000;

    @TestConfiguration
    static class StubMoi {
        @Bean
        VerificationConnector stubYemenId() {
            return new VerificationConnector() {
                @Override public String key() { return "YEMEN_ID"; }

                @Override
                @SuppressWarnings("unchecked")
                public ConnectorResponse invoke(ConnectorRequest request) {
                    Map<String, Object> bio = (Map<String, Object>) request.payload().get("biometrics");
                    boolean match = CidTestClient.MATCHING_PRINT.equals(bio.get("image"));
                    Map<String, Object> payload = new HashMap<>();
                    payload.put("verification", Map.of("verification", match ? "MATCH" : "NO_MATCH"));
                    return new ConnectorResponse(200, "stub-" + request.requestId(), payload, 3);
                }
            };
        }
    }

    record Bound(CidTestClient.Enrolled device, Map<String, Object> response) {}

    @LocalServerPort int port;
    @Autowired TenantService tenantService;
    @Autowired PlanService planService;
    @Autowired SubscriptionService subscriptionService;
    @Autowired WalletService walletService;
    @Autowired CidCitizenRepository citizens;
    @Autowired CidEnrollmentRepository enrollments;
    @Autowired CidAdminService admin;
    @Autowired PepperedHasher hasher;
    @Autowired WebhookEndpointRepository endpoints;
    @Autowired WebhookDeliveryRepository deliveries;
    @Autowired ObjectMapper objectMapper;

    CidTestClient app;
    UUID tenantId;
    String clientId, clientSecret, certKid;
    RSAPublicKey certKey;

    @BeforeEach
    void setUp() throws Exception {
        RestAssured.port = port;
        app = new CidTestClient();
        tenantId = tenantService.create(new CreateTenantRequest("CID_DC_" + System.nanoTime(), "Example Telecom", null)).id();
        tenantService.setStatus(tenantId, TenantStatus.ACTIVE);
        UUID planId = planService.create(new CreatePlanRequest("CID_DC_PLAN_" + System.nanoTime(), "CID plan", null, 0, "YER")).getId();
        for (Map.Entry<String, Long> op : Map.of("consent_open", CONSENT, "auth_otp", OTP, "auth_push", PUSH,
                "auth_bio", BIO).entrySet()) {
            planService.addEntitlement(planId, new AddPlanEntitlementRequest("CITIZEN_ID", op.getKey(), op.getValue(),
                    null, null, null));
        }
        subscriptionService.create(new CreateSubscriptionRequest(tenantId, planId, LocalDate.now(), null));
        CredentialResponse cred = tenantService.issueCredential(tenantId, new CreateCredentialRequest("cid", null));
        clientId = cred.clientId();
        clientSecret = cred.clientSecret();
        walletService.credit(tenantId, PRELOAD, WalletEntrySource.ADMIN, "seed", "test preload", "test");
        Map<String, Object> cert = provider().get("/api/v1/crypto/certificate").then().statusCode(200)
                .extract().jsonPath().getMap("$");
        certKid = (String) cert.get("kid");
        certKey = (RSAPublicKey) X509CertUtils.parse((String) cert.get("certificatePem")).getPublicKey();
    }

    @Test
    @DisplayName("moving to a new phone replaces the old one, cancels pending requests and re-issues the authenticator")
    void moveToNewPhone() throws Exception {
        String number = randomNumber();
        CidTestClient.Enrolled oldPhone = app.enroll(number);
        Instant enrolledAt = citizen(number).getEnrolledAt();
        String[] consentAndBinding = new String[2];
        byte[] oldSecret = bindAuthenticator(number, oldPhone, consentAndBinding);
        UUID endpointId = webhookEndpoint();

        String challengeId = createChallenge(number, "PAYMENT").then().statusCode(202)
                .body("steps.method", contains("PUSH")).extract().path("challengeId");
        long beforeMove = walletService.balance(tenantId) + PUSH;   // the push step is held

        // Start: the national number is active, so this is a move. The old phone keeps working meanwhile.
        Map<String, Object> started = start(number).then().statusCode(201)
                .body("kind", equalTo("DEVICE_CHANGE")).extract().jsonPath().getMap("$");
        CidTestClient.signed(oldPhone, "GET", "/app/v1/inbox", "").then().statusCode(200);

        Bound moved = completeSteps(started, number);
        assertThat(moved.response()).containsEntry("citizenStatus", "ACTIVE").containsEntry("kind", "DEVICE_CHANGE");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> authenticators = (List<Map<String, Object>>) moved.response().get("authenticators");
        assertThat(authenticators).hasSize(1);
        assertThat(authenticators.get(0)).containsEntry("bindingId", consentAndBinding[1])
                .containsEntry("providerName", "Example Telecom");
        byte[] newSecret = decryptSecret((String) authenticators.get(0).get("encryptedSecret"), moved.device().key());
        assertThat(newSecret).isNotEqualTo(oldSecret);

        // The old phone is replaced; the new one signs.
        CidTestClient.signed(oldPhone, "GET", "/app/v1/inbox", "").then().statusCode(401);
        CidTestClient.signed(moved.device(), "GET", "/app/v1/inbox", "").then().statusCode(200)
                .body("challenges.challengeId", not(hasItem(challengeId)));

        // The pending request is cancelled and its held price refunded.
        provider().get("/api/v1/cid/challenges/" + challengeId).then().statusCode(200)
                .body("status", equalTo("CANCELLED")).body("steps.status", contains("SKIPPED"));
        assertThat(walletService.balance(tenantId)).isEqualTo(beforeMove);

        // Codes from the old phone stop working; the new phone's codes work.
        verifyCode(number, Totp.code(oldSecret, Totp.step(Instant.now()), 6)).then().statusCode(422)
                .body("errorCode", equalTo(1505));
        verifyCode(number, Totp.code(newSecret, Totp.step(Instant.now()), 6)).then().statusCode(200)
                .body("result", equalTo("VALID"));

        // The provider is told; the citizen keeps their first enrollment date.
        Map<String, Map<String, Object>> events = events(endpointId);
        assertThat(events).containsKeys("citizen.device_changed", "challenge.cancelled");
        assertThat(events.get("citizen.device_changed"))
                .containsEntry("consentIds", List.of(consentAndBinding[0]))
                .containsEntry("bindingId", consentAndBinding[1]);
        assertThat(events.get("challenge.cancelled")).containsEntry("reason", "DEVICE_CHANGED")
                .containsEntry("challengeId", challengeId);
        CidCitizen after = citizen(number);
        assertThat(after.getEnrolledAt().truncatedTo(ChronoUnit.MILLIS)).isEqualTo(enrolledAt.truncatedTo(ChronoUnit.MILLIS));
        assertThat(enrollments.findById(UUID.fromString((String) started.get("enrollmentId"))).orElseThrow().getKind())
                .isEqualTo(EnrollmentKind.DEVICE_CHANGE);
    }

    @Test
    @DisplayName("suspending closes a move in progress and blocks new ones; a revoked citizen enrolls again from scratch")
    void suspendedAndRevoked() throws Exception {
        String number = randomNumber();
        CidTestClient.Enrolled oldPhone = app.enroll(number);
        UUID citizenId = citizen(number).getId();
        bindAuthenticator(number, oldPhone, new String[2]);   // this provider is approved
        createChallenge(number, "PAYMENT").then().statusCode(202);

        Map<String, Object> started = start(number).then().statusCode(201).extract().jsonPath().getMap("$");
        String id = (String) started.get("enrollmentId");
        String token = (String) started.get("enrollmentToken");
        step(id, token, "document", app.forApp(Map.of("ocrNationalNumber", number, "sdkVerdict", "PASS")))
                .then().statusCode(200);

        admin.setStatus(citizenId, CitizenStatus.SUSPENDED);
        CidEnrollment closed = enrollments.findById(UUID.fromString(id)).orElseThrow();
        assertThat(closed.getFailureReason()).isEqualTo("CITIZEN_SUSPENDED");
        step(id, token, "biometrics", app.forApp(Map.of("fingerPosition", 2, "image", CidTestClient.MATCHING_PRINT)))
                .then().statusCode(409);
        start(number).then().statusCode(423).body("errorCode", equalTo(1502));
        assertThat(admin.enrollments(EnrollmentStatus.REVIEW, PageRequest.of(0, 100)).getContent())
                .noneMatch(e -> e.id().toString().equals(id));

        admin.setStatus(citizenId, CitizenStatus.REVOKED);
        Map<String, Object> again = start(number).then().statusCode(201)
                .body("kind", equalTo("ENROLLMENT")).extract().jsonPath().getMap("$");
        Bound fresh = completeSteps(again, number);
        assertThat(fresh.response()).containsEntry("citizenStatus", "ACTIVE").containsEntry("kind", "ENROLLMENT");
        assertThat((List<?>) fresh.response().get("authenticators")).isEmpty();
        CidTestClient.signed(fresh.device(), "GET", "/app/v1/inbox", "").then().statusCode(200);
        CidTestClient.signed(oldPhone, "GET", "/app/v1/inbox", "").then().statusCode(401);

        // A consent given before the revoke does not count for the new enrollment.
        createChallenge(number, "PAYMENT").then().statusCode(409).body("errorCode", equalTo(1513));
    }

    // ------------------------------------------------------------- helpers

    private Response start(String number) throws Exception {
        return given().contentType(ContentType.JSON).body(app.forApp(Map.of("nationalNumber", number)))
                .post("/app/v1/enroll/start");
    }

    private Response step(String id, String token, String step, Map<String, Object> body) {
        return given().contentType(ContentType.JSON).header("X-Enrollment-Token", token).body(body)
                .post("/app/v1/enroll/" + id + "/" + step);
    }

    /** Document → fingerprint → new device key; returns the new device and the bind response. */
    private Bound completeSteps(Map<String, Object> started, String number) throws Exception {
        String id = (String) started.get("enrollmentId");
        String token = (String) started.get("enrollmentToken");
        step(id, token, "document", app.forApp(Map.of("ocrNationalNumber", number, "sdkVerdict", "PASS")))
                .then().statusCode(200).body("result", equalTo("PASS"));
        step(id, token, "biometrics", app.forApp(Map.of("fingerPosition", 2, "image", CidTestClient.MATCHING_PRINT)))
                .then().statusCode(200).body("result", equalTo("MATCH"));
        ECKey key = new ECKeyGenerator(Curve.P_256).generate();
        Map<String, Object> bound = given().contentType(ContentType.JSON).header("X-Enrollment-Token", token)
                .body(Map.of("publicKeyJwk", key.toPublicJWK().toJSONObject(), "platform", "IOS",
                        "pushProvider", "APNS", "pushToken", "apns-token"))
                .post("/app/v1/enroll/" + id + "/device").then().statusCode(200).extract().jsonPath().getMap("$");
        return new Bound(new CidTestClient.Enrolled((String) bound.get("deviceId"), key), bound);
    }

    private Response createChallenge(String number, String action) throws Exception {
        return provider().contentType(ContentType.JSON)
                .body(forProvider(Map.of("nationalNumber", number, "actionType", action,
                        "display", Map.of("amount", "1000", "currency", "YER"), "reference", "TRX-DC")))
                .post("/api/v1/cid/challenges");
    }

    private Response verifyCode(String number, String code) throws Exception {
        return provider().contentType(ContentType.JSON)
                .body(forProvider(Map.of("nationalNumber", number, "code", code)))
                .post("/api/v1/cid/otp/verify");
    }

    /** Consent → approve → claim the QR; fills {consentId, bindingId} and returns the secret the app received. */
    private byte[] bindAuthenticator(String number, CidTestClient.Enrolled device, String[] ids) throws Exception {
        String consentId = provider().contentType(ContentType.JSON)
                .body(forProvider(Map.of("nationalNumber", number, "purpose", "SERVICE_REGISTRATION")))
                .post("/api/v1/cid/consents").then().statusCode(202).extract().path("consentId");
        String hash = CidTestClient.signed(device, "GET", "/app/v1/consents/" + consentId, "").path("displayHash");
        JWSObject jws = new JWSObject(new JWSHeader.Builder(JWSAlgorithm.ES256).build(),
                new Payload(Map.of("typ", "cid-decision", "id", consentId, "decision", "APPROVE",
                        "displayHash", hash, "iat", Instant.now().getEpochSecond())));
        jws.sign(new ECDSASigner(device.key()));
        CidTestClient.signed(device, "POST", "/app/v1/consents/" + consentId + "/decision",
                objectMapper.writeValueAsString(Map.of("decision", "APPROVE", "jws", jws.serialize(),
                        "fingerprint", app.forApp(Map.of("fingerPosition", 2, "image", CidTestClient.MATCHING_PRINT)))))
                .then().statusCode(200).body("result", equalTo("APPROVED"));
        String qr = provider().get("/api/v1/cid/consents/" + consentId).path("authenticator.qrPayload");
        String token = URI.create(qr).getQuery().split("&")[0].substring(2);
        Map<String, Object> claimed = CidTestClient.signed(device, "POST", "/app/v1/otp-bindings/claim",
                objectMapper.writeValueAsString(Map.of("token", token))).then().statusCode(200)
                .extract().jsonPath().getMap("$");
        ids[0] = consentId;
        ids[1] = (String) claimed.get("bindingId");
        return decryptSecret((String) claimed.get("encryptedSecret"), device.key());
    }

    private UUID webhookEndpoint() {
        Instant now = Instant.now();
        return endpoints.save(WebhookEndpoint.builder().tenantId(tenantId).url("https://hooks.example.invalid/cid")
                .secret("test-secret").active(true).createdBy("test").createdAt(now).updatedAt(now).build()).getId();
    }

    /** Latest delivery payload's {@code data} per event type for the endpoint. */
    @SuppressWarnings("unchecked")
    private Map<String, Map<String, Object>> events(UUID endpointId) throws Exception {
        Map<String, Map<String, Object>> out = new HashMap<>();
        for (WebhookDelivery d : deliveries.findByEndpointIdOrderByCreatedAtDesc(endpointId, PageRequest.of(0, 50))) {
            Map<String, Object> body = objectMapper.readValue(d.getPayload(), Map.class);
            out.putIfAbsent(d.getEventType(), (Map<String, Object>) body.get("data"));
        }
        return out;
    }

    private CidCitizen citizen(String number) {
        return citizens.findByNationalNumberHash(hasher.hash(number)).orElseThrow();
    }

    private RequestSpecification provider() {
        return given().auth().preemptive().basic(clientId, clientSecret);
    }

    private Map<String, Object> forProvider(Map<String, Object> plaintext) throws Exception {
        JWEObject jwe = new JWEObject(
                new JWEHeader.Builder(JWEAlgorithm.RSA_OAEP_256, EncryptionMethod.A256GCM).keyID(certKid).build(),
                new Payload(objectMapper.writeValueAsString(plaintext)));
        jwe.encrypt(new RSAEncrypter(certKey));
        return Map.of("encryptedPayload", jwe.serialize());
    }

    private static byte[] decryptSecret(String encrypted, ECKey key) throws Exception {
        JWEObject jwe = JWEObject.parse(encrypted);
        jwe.decrypt(new ECDHDecrypter(key));
        return base32Decode((String) jwe.getPayload().toJSONObject().get("secret"));
    }

    private static byte[] base32Decode(String s) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int buffer = 0, bits = 0;
        for (char ch : s.toCharArray()) {
            buffer = (buffer << 5) | alphabet.indexOf(ch);
            bits += 5;
            if (bits >= 8) {
                out.write((buffer >> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return out.toByteArray();
    }

    private static String randomNumber() {
        return String.format("%012d", ThreadLocalRandom.current().nextLong(1_000_000_000_000L));
    }
}
