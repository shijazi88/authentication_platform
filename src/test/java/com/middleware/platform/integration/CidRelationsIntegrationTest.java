package com.middleware.platform.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.citizenid.crypto.Totp;
import com.middleware.platform.citizenid.dto.CidRelations;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.service.CidRelationsService;
import com.middleware.platform.connector.spi.ConnectorRequest;
import com.middleware.platform.connector.spi.ConnectorResponse;
import com.middleware.platform.connector.spi.VerificationConnector;
import com.middleware.platform.iam.domain.TenantStatus;
import com.middleware.platform.iam.dto.CreateCredentialRequest;
import com.middleware.platform.iam.dto.CreateTenantRequest;
import com.middleware.platform.iam.dto.CreateTenantUserRequest;
import com.middleware.platform.iam.dto.CredentialResponse;
import com.middleware.platform.iam.service.TenantService;
import com.middleware.platform.iam.service.TenantUserService;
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
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.*;

/**
 * Who approved whom (spec §5.6): support sees every provider's consents, authenticators and
 * confirmations, by provider or by citizen; a provider sees only its own, without citizen ids.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "platform.connectors.yemen-id.mode=stub")
@Import({TestContainersConfig.class, CidRelationsIntegrationTest.StubMoi.class})
@Testcontainers
class CidRelationsIntegrationTest {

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
                    return new ConnectorResponse(200, "stub-" + request.requestId(),
                            new HashMap<>(Map.of("verification", Map.of("verification", match ? "MATCH" : "NO_MATCH"))), 3);
                }
            };
        }
    }

    /** A provider with API credentials, its encryption certificate and a portal user. */
    record Provider(UUID id, String clientId, String clientSecret, String certKid, RSAPublicKey certKey, String portalToken) {}

    @LocalServerPort int port;
    @Autowired TenantService tenantService;
    @Autowired TenantUserService tenantUserService;
    @Autowired PlanService planService;
    @Autowired SubscriptionService subscriptionService;
    @Autowired WalletService walletService;
    @Autowired CidRelationsService relations;
    @Autowired CidCitizenRepository citizens;
    @Autowired PepperedHasher hasher;
    @Autowired ObjectMapper objectMapper;

    CidTestClient app;

    @BeforeEach
    void setUp() throws Exception {
        RestAssured.port = port;
        app = new CidTestClient();
    }

    @Test
    @DisplayName("support sees each provider's consents, authenticators and confirmations; a provider sees only its own")
    void relations() throws Exception {
        Provider bank = provider("Example Bank");
        Provider telecom = provider("Example Telecom");
        String number = randomNumber();
        CidTestClient.Enrolled phone = app.enroll(number);
        UUID citizenId = citizens.findByNationalNumberHash(hasher.hash(number)).orElseThrow().getId();
        String masked = "XXXX-XXXX-" + number.substring(8);

        // The bank: consent approved, authenticator claimed and used, a payment confirmed.
        String consentId = consent(bank, number, "BANK-REF-1");
        approve(phone, consentId);
        byte[] secret = claim(bank, phone, consentId);
        provider(bank).contentType(ContentType.JSON)
                .body(sealed(bank, Map.of("nationalNumber", number, "code", Totp.code(secret, Totp.step(Instant.now()), 6))))
                .post("/api/v1/cid/otp/verify").then().statusCode(200);
        String challengeId = provider(bank).contentType(ContentType.JSON)
                .body(sealed(bank, Map.of("nationalNumber", number, "actionType", "PAYMENT",
                        "display", Map.of("amount", "1000", "currency", "YER"), "reference", "TRX-9")))
                .post("/api/v1/cid/challenges").then().statusCode(202).extract().path("challengeId");
        String hash = CidTestClient.signed(phone, "GET", "/app/v1/challenges/" + challengeId, "").path("displayHash");
        decide(phone, "/app/v1/challenges/" + challengeId + "/decision", challengeId, hash, "PUSH");

        // The telecom operator: a consent still waiting.
        consent(telecom, number, "SIM-REF-7");

        // Support, by provider.
        List<CidRelations.ConsentRow> bankConsents = relations.consents(bank.id(), null, null, PageRequest.of(0, 10)).getContent();
        assertThat(bankConsents).singleElement().satisfies(c -> {
            assertThat(c.providerName()).isEqualTo("Example Bank");
            assertThat(c.status()).isEqualTo("APPROVED");
            assertThat(c.maskedNationalNumber()).isEqualTo(masked);
            assertThat(c.reference()).isEqualTo("BANK-REF-1");
            assertThat(c.citizenId()).isEqualTo(citizenId);
        });
        assertThat(relations.authenticators(bank.id(), null, null, PageRequest.of(0, 10)).getContent())
                .singleElement().satisfies(a -> {
                    assertThat(a.status()).isEqualTo("ACTIVE");
                    assertThat(a.used()).isTrue();
                });
        assertThat(relations.challenges(bank.id(), null, null, PageRequest.of(0, 10)).getContent())
                .singleElement().satisfies(ch -> {
                    assertThat(ch.status()).isEqualTo("APPROVED");
                    assertThat(ch.actionType()).isEqualTo("PAYMENT");
                    assertThat(ch.steps()).containsExactly(new CidRelations.Step("PUSH", "APPROVED"));
                });
        assertThat(relations.counts(bank.id())).isEqualTo(new CidRelations.ProviderCounts(1, 0, 0, 1, 1, 0, 0));
        assertThat(relations.counts(telecom.id())).isEqualTo(new CidRelations.ProviderCounts(0, 1, 0, 0, 0, 0, 0));

        // Support, by citizen: both providers.
        assertThat(relations.consents(null, citizenId, null, PageRequest.of(0, 10)).getContent())
                .extracting(CidRelations.ConsentRow::providerName, CidRelations.ConsentRow::status)
                .containsExactlyInAnyOrder(tuple("Example Bank", "APPROVED"), tuple("Example Telecom", "PENDING"));

        // Each provider in the client portal: only its own records, no citizen ids.
        portal(bank).get("/portal-api/cid/consents").then().statusCode(200)
                .body("content.reference", contains("BANK-REF-1"))
                .body("content[0].maskedNationalNumber", equalTo(masked))
                .body("content[0].citizenId", nullValue());
        portal(telecom).get("/portal-api/cid/consents").then().statusCode(200)
                .body("content.reference", contains("SIM-REF-7"))
                .body("content[0].status", equalTo("PENDING"));
        portal(telecom).get("/portal-api/cid/challenges").then().statusCode(200).body("content", empty());
        portal(bank).get("/portal-api/cid/challenges").then().statusCode(200)
                .body("content[0].reference", equalTo("TRX-9")).body("content[0].citizenId", nullValue());
        portal(bank).get("/portal-api/cid/counts").then().statusCode(200)
                .body("consentsApproved", equalTo(1)).body("authenticators", equalTo(1));
        portal(bank).get("/admin/cid/consents").then().statusCode(403);   // a portal token is not an admin token
    }

    // ------------------------------------------------------------- helpers

    private Provider provider(String name) throws Exception {
        UUID id = tenantService.create(new CreateTenantRequest("CID_REL_" + System.nanoTime(), name, null)).id();
        tenantService.setStatus(id, TenantStatus.ACTIVE);
        UUID planId = planService.create(new CreatePlanRequest("CID_REL_PLAN_" + System.nanoTime(), "CID plan", null, 0, "YER")).getId();
        for (String op : List.of("consent_open", "auth_otp", "auth_push", "auth_bio")) {
            planService.addEntitlement(planId, new AddPlanEntitlementRequest("CITIZEN_ID", op, 1_000L, null, null, null));
        }
        subscriptionService.create(new CreateSubscriptionRequest(id, planId, LocalDate.now(), null));
        walletService.credit(id, 100_000, WalletEntrySource.ADMIN, "seed", "test preload", "test");
        CredentialResponse cred = tenantService.issueCredential(id, new CreateCredentialRequest("cid", null));
        Map<String, Object> cert = given().auth().preemptive().basic(cred.clientId(), cred.clientSecret())
                .get("/api/v1/crypto/certificate").then().statusCode(200).extract().jsonPath().getMap("$");
        String email = "ops+" + System.nanoTime() + "@example.com";
        tenantUserService.create(id, new CreateTenantUserRequest(email, "Portal#12345", "Ops"));
        String token = given().contentType(ContentType.JSON).body(Map.of("email", email, "password", "Portal#12345"))
                .post("/portal-api/auth/login").then().statusCode(200).extract().path("accessToken");
        return new Provider(id, cred.clientId(), cred.clientSecret(), (String) cert.get("kid"),
                (RSAPublicKey) X509CertUtils.parse((String) cert.get("certificatePem")).getPublicKey(), token);
    }

    private RequestSpecification provider(Provider p) {
        return given().auth().preemptive().basic(p.clientId(), p.clientSecret());
    }

    private RequestSpecification portal(Provider p) {
        return given().header("Authorization", "Bearer " + p.portalToken());
    }

    private Map<String, Object> sealed(Provider p, Map<String, Object> plaintext) throws Exception {
        JWEObject jwe = new JWEObject(
                new JWEHeader.Builder(JWEAlgorithm.RSA_OAEP_256, EncryptionMethod.A256GCM).keyID(p.certKid()).build(),
                new Payload(objectMapper.writeValueAsString(plaintext)));
        jwe.encrypt(new RSAEncrypter(p.certKey()));
        return Map.of("encryptedPayload", jwe.serialize());
    }

    private String consent(Provider p, String number, String reference) throws Exception {
        return provider(p).contentType(ContentType.JSON)
                .body(sealed(p, Map.of("nationalNumber", number, "purpose", "ACCOUNT_OPENING", "reference", reference)))
                .post("/api/v1/cid/consents").then().statusCode(202).extract().path("consentId");
    }

    private void approve(CidTestClient.Enrolled phone, String consentId) throws Exception {
        String hash = CidTestClient.signed(phone, "GET", "/app/v1/consents/" + consentId, "").path("displayHash");
        JWSObject jws = new JWSObject(new JWSHeader.Builder(JWSAlgorithm.ES256).build(),
                new Payload(Map.of("typ", "cid-decision", "id", consentId, "decision", "APPROVE",
                        "displayHash", hash, "iat", Instant.now().getEpochSecond())));
        jws.sign(new ECDSASigner(phone.key()));
        CidTestClient.signed(phone, "POST", "/app/v1/consents/" + consentId + "/decision",
                objectMapper.writeValueAsString(Map.of("decision", "APPROVE", "jws", jws.serialize(),
                        "fingerprint", app.forApp(Map.of("fingerPosition", 2, "image", CidTestClient.MATCHING_PRINT)))))
                .then().statusCode(200).body("result", equalTo("APPROVED"));
    }

    private void decide(CidTestClient.Enrolled phone, String path, String id, String hash, String method) throws Exception {
        JWSObject jws = new JWSObject(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(phone.deviceId()).build(),
                new Payload(Map.of("typ", "cid-decision", "id", id, "decision", "APPROVE", "displayHash", hash,
                        "method", method, "iat", Instant.now().getEpochSecond())));
        jws.sign(new ECDSASigner(phone.key()));
        CidTestClient.signed(phone, "POST", path,
                objectMapper.writeValueAsString(Map.of("decision", "APPROVE", "jws", jws.serialize())))
                .then().statusCode(200).body("result", equalTo("APPROVED"));
    }

    private byte[] claim(Provider p, CidTestClient.Enrolled phone, String consentId) throws Exception {
        String qr = provider(p).get("/api/v1/cid/consents/" + consentId).path("authenticator.qrPayload");
        String token = URI.create(qr).getQuery().split("&")[0].substring(2);
        String encrypted = CidTestClient.signed(phone, "POST", "/app/v1/otp-bindings/claim",
                objectMapper.writeValueAsString(Map.of("token", token))).then().statusCode(200).extract().path("encryptedSecret");
        JWEObject jwe = JWEObject.parse(encrypted);
        jwe.decrypt(new ECDHDecrypter(phone.key()));
        return base32((String) jwe.getPayload().toJSONObject().get("secret"));
    }

    private static byte[] base32(String s) {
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
