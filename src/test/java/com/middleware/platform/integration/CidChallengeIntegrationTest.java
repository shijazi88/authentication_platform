package com.middleware.platform.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.middleware.platform.citizenid.crypto.Totp;
import com.middleware.platform.citizenid.domain.CidChallenge;
import com.middleware.platform.citizenid.repo.CidChallengeRepository;
import com.middleware.platform.citizenid.service.ChallengeService;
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
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.ECDHDecrypter;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.RSAEncrypter;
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
import org.testcontainers.junit.jupiter.Testcontainers;

import java.net.URI;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;

/**
 * Transaction confirmation over HTTP against a real MySQL with MOI stubbed:
 * the risk policy's steps, push and fingerprint answers signed by the device,
 * an OTP step completed through the code check — and each step billed only
 * when earned.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "platform.connectors.yemen-id.mode=stub")
@Import({TestContainersConfig.class, CidChallengeIntegrationTest.StubMoi.class})
@Testcontainers
class CidChallengeIntegrationTest {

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

    @LocalServerPort int port;
    @Autowired TenantService tenantService;
    @Autowired PlanService planService;
    @Autowired SubscriptionService subscriptionService;
    @Autowired WalletService walletService;
    @Autowired ChallengeService challengeService;
    @Autowired CidChallengeRepository challengeRepository;
    @Autowired ObjectMapper objectMapper;

    CidTestClient app;
    UUID tenantId;
    String clientId, clientSecret, certKid;
    RSAPublicKey certKey;

    @BeforeEach
    void setUp() throws Exception {
        RestAssured.port = port;
        app = new CidTestClient();
        tenantId = tenantService.create(new CreateTenantRequest("CID_CH_" + System.nanoTime(), "Yemen Kuwait Bank", null)).id();
        tenantService.setStatus(tenantId, TenantStatus.ACTIVE);
        UUID planId = planService.create(new CreatePlanRequest("CID_CH_PLAN_" + System.nanoTime(), "CID plan", null, 0, "YER")).getId();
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
    @DisplayName("a new recipient takes a push then a fingerprint; both are billed once earned")
    void pushThenFingerprint() throws Exception {
        String number = randomNumber();
        CidTestClient.Enrolled device = app.enroll(number);
        approveConsent(number, device);
        long start = walletService.balance(tenantId);

        Map<String, Object> created = createChallenge(number, "PAYMENT_NEW_RECIPIENT", "PUSH")
                .then().statusCode(202)
                .body("policyRaised", equalTo(true))
                .body("steps.method", contains("PUSH", "BIOMETRIC"))
                .body("steps.status", contains("PENDING", "WAITING"))
                .extract().jsonPath().getMap("$");
        String id = (String) created.get("challengeId");
        assertThat(walletService.balance(tenantId)).isEqualTo(start - PUSH - BIO);   // both held

        CidTestClient.signed(device, "GET", "/app/v1/inbox", "").then().statusCode(200)
                .body("challenges.challengeId", hasItem(id))
                .body("challenges.find { it.challengeId == '" + id + "' }.currentMethod", equalTo("PUSH"));
        Response view = CidTestClient.signed(device, "GET", "/app/v1/challenges/" + id, "");
        view.then().statusCode(200).body("display.amount", equalTo("250000"))
                .body("display.recipientName", equalTo("Ahmed S***")).body("currentMethod", equalTo("PUSH"));
        String hash = view.path("displayHash");

        decide(device, id, "APPROVE", hash, "PUSH", null).then().statusCode(200)
                .body("result", equalTo("APPROVED")).body("currentMethod", equalTo("BIOMETRIC"));
        decide(device, id, "APPROVE", hash, "PUSH", CidTestClient.MATCHING_PRINT)
                .then().statusCode(401);   // signed for the wrong step
        decide(device, id, "APPROVE", hash, "BIOMETRIC", CidTestClient.OTHER_PRINT).then().statusCode(200)
                .body("result", equalTo("NO_MATCH")).body("attemptsLeft", equalTo(2));
        decide(device, id, "APPROVE", hash, "BIOMETRIC", CidTestClient.MATCHING_PRINT).then().statusCode(200)
                .body("result", equalTo("APPROVED")).body("status", equalTo("APPROVED"));

        provider().get("/api/v1/cid/challenges/" + id).then().statusCode(200)
                .body("status", equalTo("APPROVED"))
                .body("steps.status", contains("APPROVED", "APPROVED"))
                .body("steps.signature", everyItem(notNullValue()));
        assertThat(walletService.balance(tenantId)).isEqualTo(start - PUSH - BIO);
    }

    @Test
    @DisplayName("confirmations need the customer's consent first; a LOGIN challenge is an OTP step completed through the code check")
    void otpStep() throws Exception {
        String number = randomNumber();
        CidTestClient.Enrolled device = app.enroll(number);
        createChallenge(number, "PAYMENT", null).then().statusCode(409).body("errorCode", equalTo(1513));   // no consent yet
        String consentId = approveConsent(number, device);
        createChallenge(number, "LOGIN", null).then().statusCode(409).body("errorCode", equalTo(1504));   // no authenticator yet

        byte[] secret = claimAuthenticator(consentId, device);
        long afterConsent = walletService.balance(tenantId);
        String id = createChallenge(number, "LOGIN", null).then().statusCode(202)
                .body("steps.method", contains("OTP")).extract().path("challengeId");
        decide(device, id, "APPROVE", "0".repeat(64), "OTP", null).then().statusCode(409);   // a code step, not an app answer

        String code = Totp.code(secret, Totp.step(Instant.now()), 6);
        provider().contentType(ContentType.JSON)
                .body(forProvider(Map.of("nationalNumber", number, "code", code, "challengeId", id)))
                .post("/api/v1/cid/otp/verify").then().statusCode(200).body("result", equalTo("VALID"));
        provider().get("/api/v1/cid/challenges/" + id).then().body("status", equalTo("APPROVED"));
        assertThat(walletService.balance(tenantId)).isEqualTo(afterConsent - OTP);   // held at creation, kept on a valid code
    }

    @Test
    @DisplayName("rejected and expired challenges refund what was not earned; an answered push is billed")
    void refunds() throws Exception {
        String number = randomNumber();
        CidTestClient.Enrolled device = app.enroll(number);
        approveConsent(number, device);
        long start = walletService.balance(tenantId);

        String credential = createChallenge(number, "CREDENTIAL_CHANGE", null).then().statusCode(202)
                .body("steps.method", contains("BIOMETRIC")).extract().path("challengeId");
        String hash = CidTestClient.signed(device, "GET", "/app/v1/challenges/" + credential, "").path("displayHash");
        decide(device, credential, "REJECT", hash, "BIOMETRIC", null).then().statusCode(200)
                .body("result", equalTo("REJECTED"));
        assertThat(walletService.balance(tenantId)).isEqualTo(start);   // no MOI verdict → refunded

        String payment = createChallenge(number, "PAYMENT", null).then().statusCode(202).extract().path("challengeId");
        String paymentHash = CidTestClient.signed(device, "GET", "/app/v1/challenges/" + payment, "").path("displayHash");
        decide(device, payment, "REJECT", paymentHash, "PUSH", null).then().statusCode(200);
        assertThat(walletService.balance(tenantId)).isEqualTo(start - PUSH);   // the citizen answered

        String expired = createChallenge(number, "PAYMENT", null).then().statusCode(202).extract().path("challengeId");
        CidChallenge row = challengeRepository.findById(UUID.fromString(expired)).orElseThrow();
        row.setExpiresAt(Instant.now().minusSeconds(5));
        challengeRepository.save(row);
        assertThat(challengeService.expirePending()).isGreaterThanOrEqualTo(1);
        provider().get("/api/v1/cid/challenges/" + expired).then()
                .body("status", equalTo("EXPIRED")).body("steps.status", contains("EXPIRED"));
        assertThat(walletService.balance(tenantId)).isEqualTo(start - PUSH);

        createChallenge(number, "WIRE_EVERYTHING", null).then().statusCode(400).body("errorCode", equalTo(1002));
        provider().contentType(ContentType.JSON)
                .body(forProvider(Map.of("nationalNumber", number, "actionType", "PAYMENT",
                        "display", Map.of("password", "x"))))
                .post("/api/v1/cid/challenges").then().statusCode(400);
    }

    // ------------------------------------------------------------- helpers

    private Response createChallenge(String number, String action, String requested) throws Exception {
        Map<String, Object> req = new HashMap<>();
        req.put("nationalNumber", number);
        req.put("actionType", action);
        if (requested != null) req.put("requestedMethod", requested);
        req.put("display", Map.of("amount", "250000", "currency", "YER", "recipientName", "Ahmed S***",
                "recipientAccount", "****4521"));
        req.put("reference", "TRX-1");
        return provider().contentType(ContentType.JSON).body(forProvider(req)).post("/api/v1/cid/challenges");
    }

    private Response decide(CidTestClient.Enrolled device, String id, String decision, String displayHash,
                            String method, String print) throws Exception {
        JWSObject jws = new JWSObject(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(device.deviceId()).build(),
                new Payload(Map.of("typ", "cid-decision", "id", id, "decision", decision, "displayHash", displayHash,
                        "method", method, "iat", Instant.now().getEpochSecond())));
        jws.sign(new ECDSASigner(device.key()));
        Map<String, Object> body = new HashMap<>();
        body.put("decision", decision);
        body.put("jws", jws.serialize());
        if (print != null) body.put("fingerprint", app.forApp(Map.of("fingerPosition", 2, "image", print)));
        return CidTestClient.signed(device, "POST", "/app/v1/challenges/" + id + "/decision",
                objectMapper.writeValueAsString(body));
    }

    /** The provider asks for consent and the citizen approves it with a fingerprint; returns the consent id. */
    private String approveConsent(String number, CidTestClient.Enrolled device) throws Exception {
        String consentId = provider().contentType(ContentType.JSON)
                .body(forProvider(Map.of("nationalNumber", number, "purpose", "ACCOUNT_OPENING")))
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
        return consentId;
    }

    /** Claims the consent's authenticator QR; returns the TOTP secret the app received. */
    private byte[] claimAuthenticator(String consentId, CidTestClient.Enrolled device) throws Exception {
        String qr = provider().get("/api/v1/cid/consents/" + consentId).path("authenticator.qrPayload");
        String token = URI.create(qr).getQuery().split("&")[0].substring(2);
        String encrypted = CidTestClient.signed(device, "POST", "/app/v1/otp-bindings/claim",
                objectMapper.writeValueAsString(Map.of("token", token))).then().statusCode(200).extract().path("encryptedSecret");
        JWEObject jwe = JWEObject.parse(encrypted);
        jwe.decrypt(new ECDHDecrypter(device.key()));
        return base32Decode((String) jwe.getPayload().toJSONObject().get("secret"));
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
