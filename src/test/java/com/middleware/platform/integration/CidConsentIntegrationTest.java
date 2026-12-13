package com.middleware.platform.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.middleware.platform.citizenid.crypto.Totp;
import com.middleware.platform.citizenid.domain.CidConsent;
import com.middleware.platform.citizenid.repo.CidConsentRepository;
import com.middleware.platform.citizenid.service.ConsentService;
import com.middleware.platform.connector.spi.ConnectorRequest;
import com.middleware.platform.connector.spi.ConnectorResponse;
import com.middleware.platform.connector.spi.VerificationConnector;
import com.middleware.platform.iam.domain.TenantStatus;
import com.middleware.platform.iam.dto.CreateCredentialRequest;
import com.middleware.platform.iam.dto.CreateTenantRequest;
import com.middleware.platform.iam.dto.CredentialResponse;
import com.middleware.platform.iam.dto.TenantResponse;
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
 * Service-provider consent and the built-in authenticator, over HTTP against a
 * real MySQL with MOI stubbed: the provider asks, the citizen approves in the
 * app with a fingerprint, the provider gets the projected identity and a QR,
 * the app claims the secret, the provider checks a code — and the wallet is
 * charged only for what succeeded.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "platform.connectors.yemen-id.mode=stub")
@Import({TestContainersConfig.class, CidConsentIntegrationTest.StubMoi.class})
@Testcontainers
class CidConsentIntegrationTest {

    static final long CONSENT_PRICE = 25_000;
    static final long OTP_PRICE = 5_000;
    static final long PRELOAD = 100_000;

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
                    if (match) {
                        payload.put("person", Map.of(
                                "demographics", Map.of("firstName", "Ahmed", "familyName", "Saleh"),
                                "cards", List.of(Map.of("cardNumber", "C-1"))));
                    }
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
    @Autowired ConsentService consentService;
    @Autowired CidConsentRepository consentRepository;
    @Autowired ObjectMapper objectMapper;

    CidTestClient app;
    UUID tenantId;
    String tenantCode;
    String clientId;
    String clientSecret;
    String certKid;
    RSAPublicKey certKey;

    @BeforeEach
    void setUp() throws Exception {
        RestAssured.port = port;
        app = new CidTestClient();

        tenantCode = "CID_PROVIDER_" + System.nanoTime();
        TenantResponse tenant = tenantService.create(new CreateTenantRequest(tenantCode, "Sabafon Telecom", null));
        tenantId = tenant.id();
        tenantService.setStatus(tenantId, TenantStatus.ACTIVE);
        UUID planId = planService.create(new CreatePlanRequest("CID_PLAN_" + System.nanoTime(), "CID test plan",
                null, 0, "YER")).getId();
        planService.addEntitlement(planId, new AddPlanEntitlementRequest("YEMEN_ID", "verify", null, null, null,
                List.of("person.demographics")));
        planService.addEntitlement(planId, new AddPlanEntitlementRequest("CITIZEN_ID", "consent_open", CONSENT_PRICE,
                null, null, null));
        planService.addEntitlement(planId, new AddPlanEntitlementRequest("CITIZEN_ID", "auth_otp", OTP_PRICE,
                null, null, null));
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
    @DisplayName("approve with a fingerprint → identity + QR → app claims the secret → provider checks a code")
    void consentThenAuthenticator() throws Exception {
        String number = randomNumber();
        CidTestClient.Enrolled device = app.enroll(number);

        String consentId = provider().contentType(ContentType.JSON)
                .body(forProvider(Map.of("nationalNumber", dashed(number), "purpose", "SERVICE_REGISTRATION",
                        "reference", "SIM-123", "requestedFields", List.of("person.demographics", "person.cards"))))
                .post("/api/v1/cid/consents").then().statusCode(202)
                .body("status", equalTo("PENDING")).extract().path("consentId");
        assertThat(walletService.balance(tenantId)).isEqualTo(PRELOAD - CONSENT_PRICE);   // held

        provider().contentType(ContentType.JSON)
                .body(forProvider(Map.of("nationalNumber", number, "purpose", "SERVICE_REGISTRATION")))
                .post("/api/v1/cid/consents").then().statusCode(409).body("errorCode", equalTo(1503));

        CidTestClient.signed(device, "GET", "/app/v1/inbox", "").then().statusCode(200)
                .body("consents.consentId", hasItem(consentId))
                .body("consents.providerName", hasItem("Sabafon Telecom"));
        String displayHash = CidTestClient.signed(device, "GET", "/app/v1/consents/" + consentId, "")
                .then().statusCode(200).body("purpose", equalTo("SERVICE_REGISTRATION"))
                .extract().path("displayHash");

        decide(device, consentId, "APPROVE", displayHash, CidTestClient.OTHER_PRINT).then().statusCode(200)
                .body("result", equalTo("NO_MATCH")).body("attemptsLeft", equalTo(2));
        decide(device, consentId, "APPROVE", displayHash, CidTestClient.MATCHING_PRINT).then().statusCode(200)
                .body("result", equalTo("APPROVED"));

        Response consent = provider().get("/api/v1/cid/consents/" + consentId);
        consent.then().statusCode(200)
                .body("status", equalTo("APPROVED"))
                .body("approvalMethod", equalTo("FINGERPRINT"))
                .body("fieldsReleased", contains("person.demographics"))   // the plan allows demographics only
                .body("identity.person.demographics.firstName", equalTo("Ahmed"))
                .body("identity.person.cards", nullValue())
                .body("evidence.deviceId", equalTo(device.deviceId()))
                .body("authenticator.status", equalTo("ISSUED"));
        String qr = consent.path("authenticator.qrPayload");
        assertThat(qr).startsWith("yemenid://bind?t=").endsWith("&p=" + tenantCode);
        String token = URI.create(qr).getQuery().split("&")[0].substring(2);

        Map<String, Object> claim = CidTestClient.signed(device, "POST", "/app/v1/otp-bindings/claim",
                json(Map.of("token", token))).then().statusCode(200)
                .body("providerName", equalTo("Sabafon Telecom")).body("digits", equalTo(6))
                .extract().jsonPath().getMap("$");
        CidTestClient.signed(device, "POST", "/app/v1/otp-bindings/claim", json(Map.of("token", token)))
                .then().statusCode(410).body("errorCode", equalTo(1508));   // one-time

        JWEObject secretJwe = JWEObject.parse((String) claim.get("encryptedSecret"));
        secretJwe.decrypt(new ECDHDecrypter(device.key()));
        byte[] secret = base32Decode((String) secretJwe.getPayload().toJSONObject().get("secret"));
        String code = Totp.code(secret, Totp.step(Instant.now()), 6);

        provider().contentType(ContentType.JSON).body(forProvider(Map.of("nationalNumber", number, "code", code)))
                .post("/api/v1/cid/otp/verify").then().statusCode(200)
                .body("result", equalTo("VALID")).body("bindingStatus", equalTo("ACTIVE"));
        provider().contentType(ContentType.JSON).body(forProvider(Map.of("nationalNumber", number, "code", code)))
                .post("/api/v1/cid/otp/verify").then().statusCode(422).body("errorCode", equalTo(1505));   // replay

        assertThat(walletService.balance(tenantId)).isEqualTo(PRELOAD - CONSENT_PRICE - OTP_PRICE);

        // The customer removes the provider's codes in the app: codes stop working; removing twice is fine.
        String bindingId = (String) claim.get("bindingId");
        CidTestClient.signed(device, "POST", "/app/v1/otp-bindings/" + bindingId + "/revoke", "").then().statusCode(204);
        CidTestClient.signed(device, "POST", "/app/v1/otp-bindings/" + bindingId + "/revoke", "").then().statusCode(204);
        String next = Totp.code(secret, Totp.step(Instant.now()) + 1, 6);
        provider().contentType(ContentType.JSON).body(forProvider(Map.of("nationalNumber", number, "code", next)))
                .post("/api/v1/cid/otp/verify").then().statusCode(409).body("errorCode", equalTo(1504));
    }

    @Test
    @DisplayName("declined, cancelled and expired consents are refunded; bad requests are refused")
    void refundsAndRefusals() throws Exception {
        String number = randomNumber();
        CidTestClient.Enrolled device = app.enroll(number);

        String declined = createConsent(number);
        String hash = CidTestClient.signed(device, "GET", "/app/v1/consents/" + declined, "").path("displayHash");
        decide(device, declined, "APPROVE", "0".repeat(64), CidTestClient.MATCHING_PRINT)
                .then().statusCode(401);   // signed a different display
        decide(device, declined, "REJECT", hash, null).then().statusCode(200).body("result", equalTo("REJECTED"));
        provider().get("/api/v1/cid/consents/" + declined).then()
                .body("status", equalTo("REJECTED")).body("rejectReason", equalTo("CITIZEN_DECLINED"));
        assertThat(walletService.balance(tenantId)).isEqualTo(PRELOAD);

        String cancelled = createConsent(number);
        provider().post("/api/v1/cid/consents/" + cancelled + "/cancel").then().statusCode(200)
                .body("status", equalTo("CANCELLED"));
        assertThat(walletService.balance(tenantId)).isEqualTo(PRELOAD);

        String expired = createConsent(number);
        CidConsent row = consentRepository.findById(UUID.fromString(expired)).orElseThrow();
        row.setExpiresAt(Instant.now().minusSeconds(5));
        consentRepository.save(row);
        assertThat(consentService.expirePending()).isGreaterThanOrEqualTo(1);
        provider().get("/api/v1/cid/consents/" + expired).then().body("status", equalTo("EXPIRED"));
        assertThat(walletService.balance(tenantId)).isEqualTo(PRELOAD);

        provider().contentType(ContentType.JSON).body(forProvider(Map.of("nationalNumber", number, "code", "123456")))
                .post("/api/v1/cid/otp/verify").then().statusCode(409).body("errorCode", equalTo(1504));
        provider().contentType(ContentType.JSON)
                .body(forProvider(Map.of("nationalNumber", randomNumber(), "purpose", "ACCOUNT_OPENING")))
                .post("/api/v1/cid/consents").then().statusCode(404).body("errorCode", equalTo(1501));
        provider().contentType(ContentType.JSON)
                .body(forProvider(Map.of("nationalNumber", number, "purpose", "LOTTERY")))
                .post("/api/v1/cid/consents").then().statusCode(400).body("errorCode", equalTo(1002));
        provider().contentType(ContentType.JSON).body(Map.of("nationalNumber", number, "purpose", "KYC_UPDATE"))
                .post("/api/v1/cid/consents").then().statusCode(400);   // plaintext refused
        given().contentType(ContentType.JSON).body(forProvider(Map.of("nationalNumber", number)))
                .post("/api/v1/cid/consents").then().statusCode(401);   // no API key
    }

    // ------------------------------------------------------------- helpers

    private String createConsent(String number) throws Exception {
        return provider().contentType(ContentType.JSON)
                .body(forProvider(Map.of("nationalNumber", number, "purpose", "ACCOUNT_OPENING")))
                .post("/api/v1/cid/consents").then().statusCode(202).extract().path("consentId");
    }

    private Response decide(CidTestClient.Enrolled device, String consentId, String decision, String displayHash,
                            String print) throws Exception {
        JWSObject jws = new JWSObject(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(device.deviceId()).build(),
                new Payload(Map.of("typ", "cid-decision", "id", consentId, "decision", decision,
                        "displayHash", displayHash, "iat", Instant.now().getEpochSecond())));
        jws.sign(new ECDSASigner(device.key()));
        Map<String, Object> body = new HashMap<>();
        body.put("decision", decision);
        body.put("jws", jws.serialize());
        if (print != null) body.put("fingerprint", app.forApp(Map.of("fingerPosition", 2, "image", print)));
        return CidTestClient.signed(device, "POST", "/app/v1/consents/" + consentId + "/decision", json(body));
    }

    private io.restassured.specification.RequestSpecification provider() {
        return given().auth().preemptive().basic(clientId, clientSecret);
    }

    private Map<String, Object> forProvider(Map<String, Object> plaintext) throws Exception {
        JWEObject jwe = new JWEObject(
                new JWEHeader.Builder(JWEAlgorithm.RSA_OAEP_256, EncryptionMethod.A256GCM).keyID(certKid).build(),
                new Payload(objectMapper.writeValueAsString(plaintext)));
        jwe.encrypt(new RSAEncrypter(certKey));
        return Map.of("encryptedPayload", jwe.serialize());
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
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

    private static String dashed(String n) {
        return n.substring(0, 4) + "-" + n.substring(4, 8) + "-" + n.substring(8);
    }
}
