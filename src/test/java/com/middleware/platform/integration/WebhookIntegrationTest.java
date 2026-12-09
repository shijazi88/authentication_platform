package com.middleware.platform.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.middleware.platform.webhook.domain.DeliveryStatus;
import com.middleware.platform.webhook.domain.WebhookDelivery;
import com.middleware.platform.webhook.repo.WebhookDeliveryRepository;
import com.middleware.platform.webhook.service.WebhookDispatcher;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.RSAEncrypter;
import com.nimbusds.jose.util.X509CertUtils;
import com.sun.net.httpserver.HttpServer;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.AfterEach;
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

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;

/**
 * Webhooks end to end against a real MySQL and a real HTTP receiver: the
 * provider registers a URL in the portal, a consent decision queues an event
 * in the same transaction, the dispatcher sends it signed, failures are
 * retried, a dead delivery can be resent.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "platform.connectors.yemen-id.mode=stub",
        "platform.webhooks.require-https=false",
        "platform.webhooks.allow-private-targets=true",
        "platform.webhooks.dispatch-initial-delay=PT1H"   // the test drives the dispatcher itself
})
@Import({TestContainersConfig.class, WebhookIntegrationTest.StubMoi.class})
@Testcontainers
class WebhookIntegrationTest {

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
                    if (match) payload.put("person", Map.of("demographics", Map.of("firstName", "Ahmed")));
                    return new ConnectorResponse(200, "stub", payload, 3);
                }
            };
        }
    }

    record Received(Map<String, String> headers, String body) {}

    @LocalServerPort int port;
    @Autowired TenantService tenantService;
    @Autowired TenantUserService tenantUserService;
    @Autowired PlanService planService;
    @Autowired SubscriptionService subscriptionService;
    @Autowired WalletService walletService;
    @Autowired WebhookDispatcher dispatcher;
    @Autowired WebhookDeliveryRepository deliveryRepository;
    @Autowired ObjectMapper objectMapper;

    HttpServer receiver;
    final BlockingQueue<Received> received = new LinkedBlockingQueue<>();
    final AtomicInteger answer = new AtomicInteger(200);

    CidTestClient app;
    String clientId, clientSecret, certKid, portalToken;
    RSAPublicKey certKey;

    @BeforeEach
    void setUp() throws Exception {
        // Wildcard bind: on macOS a 127.0.0.1 bind can be handed the same port as the app's
        // wildcard listener, and the test's own requests would then reach the receiver.
        receiver = HttpServer.create(new InetSocketAddress(0), 0);
        receiver.createContext("/hook", exchange -> {
            Map<String, String> headers = new HashMap<>();
            exchange.getRequestHeaders().forEach((k, v) -> headers.put(k.toLowerCase(Locale.ROOT), v.get(0)));
            received.add(new Received(headers, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            exchange.sendResponseHeaders(answer.get(), -1);
            exchange.close();
        });
        receiver.start();

        RestAssured.port = port;
        app = new CidTestClient();
        UUID tenantId = tenantService.create(new CreateTenantRequest("WH_" + System.nanoTime(), "Tihama Insurance", null)).id();
        tenantService.setStatus(tenantId, TenantStatus.ACTIVE);
        UUID planId = planService.create(new CreatePlanRequest("WH_PLAN_" + System.nanoTime(), "plan", null, 0, "YER")).getId();
        planService.addEntitlement(planId, new AddPlanEntitlementRequest("CITIZEN_ID", "consent_open", 0L, null, null, null));
        subscriptionService.create(new CreateSubscriptionRequest(tenantId, planId, LocalDate.now(), null));
        CredentialResponse cred = tenantService.issueCredential(tenantId, new CreateCredentialRequest("wh", null));
        clientId = cred.clientId();
        clientSecret = cred.clientSecret();
        walletService.credit(tenantId, 10_000, WalletEntrySource.ADMIN, "seed", "test", "test");
        Map<String, Object> cert = provider().get("/api/v1/crypto/certificate").then().statusCode(200)
                .extract().jsonPath().getMap("$");
        certKid = (String) cert.get("kid");
        certKey = (RSAPublicKey) X509CertUtils.parse((String) cert.get("certificatePem")).getPublicKey();

        String email = "ops" + System.nanoTime() + "@tihama.example";
        tenantUserService.create(tenantId, new CreateTenantUserRequest(email, "Portal#12345", "Ops"));
        portalToken = given().contentType(ContentType.JSON).body(Map.of("email", email, "password", "Portal#12345"))
                .post("/portal-api/auth/login").then().statusCode(200).extract().path("accessToken");
    }

    @AfterEach
    void stopReceiver() {
        receiver.stop(0);
    }

    @Test
    @DisplayName("an approved consent reaches the provider signed; the payload carries no identity")
    void signedDelivery() throws Exception {
        portal().contentType(ContentType.JSON).body(Map.of("url", hookUrl(), "events", List.of("bogus.event")))
                .post("/portal-api/webhooks").then().statusCode(400);
        Map<String, Object> endpoint = portal().contentType(ContentType.JSON)
                .body(Map.of("url", hookUrl(), "events", List.of("consent.approved", "consent.rejected")))
                .post("/portal-api/webhooks").then().statusCode(201).extract().jsonPath().getMap("$");
        String secret = (String) endpoint.get("secret");
        assertThat(secret).startsWith("whsec_");
        portal().get("/portal-api/webhooks").then().statusCode(200).body("[0].secret", nullValue());

        String consentId = approvedConsent();
        assertThat(dispatcher.dispatchDue()).isEqualTo(1);
        Received r = received.poll(10, TimeUnit.SECONDS);
        assertThat(r).isNotNull();
        assertThat(r.headers()).containsEntry("x-motabiq-event", "consent.approved");
        String ts = r.headers().get("x-motabiq-timestamp");
        assertThat(r.headers().get("x-motabiq-signature")).isEqualTo("v1=" + hmac(secret, ts + "." + r.body()));
        Map<String, Object> event = objectMapper.readValue(r.body(), Map.class);
        assertThat(event).containsEntry("type", "consent.approved").containsKey("eventId");
        assertThat(((Map<?, ?>) event.get("data")).get("consentId")).isEqualTo(consentId);
        assertThat(r.body()).doesNotContain("Ahmed");   // identity is fetched with GET, never pushed

        portal().get("/portal-api/webhooks/" + endpoint.get("id") + "/deliveries").then().statusCode(200)
                .body("[0].status", equalTo("DELIVERED")).body("[0].attempts", equalTo(1));
    }

    @Test
    @DisplayName("a failing receiver is retried on schedule, goes dead, and can be resent from the portal")
    void retriesAndDeadLetter() throws Exception {
        String endpointId = portal().contentType(ContentType.JSON).body(Map.of("url", hookUrl()))
                .post("/portal-api/webhooks").then().statusCode(201).extract().path("id");
        answer.set(500);
        portal().post("/portal-api/webhooks/" + endpointId + "/test").then().statusCode(202);

        dispatcher.dispatchDue();
        assertThat(received.poll(10, TimeUnit.SECONDS)).isNotNull();
        WebhookDelivery d = onlyDelivery(endpointId);
        assertThat(d.getStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(d.getAttempts()).isEqualTo(1);
        assertThat(d.getResponseCode()).isEqualTo(500);
        assertThat(d.getNextRetryAt()).isAfter(Instant.now().plusSeconds(50));   // first retry after a minute

        // Jump to the last allowed attempt: one more failure makes it dead.
        d.setAttempts(5);
        d.setNextRetryAt(Instant.now());
        deliveryRepository.save(d);
        dispatcher.dispatchDue();
        assertThat(onlyDelivery(endpointId).getStatus()).isEqualTo(DeliveryStatus.DEAD);

        answer.set(200);
        portal().post("/portal-api/webhooks/deliveries/" + d.getId() + "/retry").then().statusCode(202);
        dispatcher.dispatchDue();
        WebhookDelivery resent = onlyDelivery(endpointId);
        assertThat(resent.getStatus()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(resent.getAttempts()).isEqualTo(1);

        portal().delete("/portal-api/webhooks/" + endpointId).then().statusCode(204);
        portal().get("/portal-api/webhooks").then().body("find { it.id == '" + endpointId + "' }.active", equalTo(false));
    }

    // ------------------------------------------------------------- helpers

    private String approvedConsent() throws Exception {
        String number = String.format("%012d", ThreadLocalRandom.current().nextLong(1_000_000_000_000L));
        CidTestClient.Enrolled device = app.enroll(number);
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
        return consentId;
    }

    private WebhookDelivery onlyDelivery(String endpointId) {
        List<WebhookDelivery> all = deliveryRepository.findByEndpointIdOrderByCreatedAtDesc(UUID.fromString(endpointId),
                org.springframework.data.domain.PageRequest.of(0, 10));
        assertThat(all).hasSize(1);
        return all.get(0);
    }

    private String hookUrl() {
        return "http://127.0.0.1:" + receiver.getAddress().getPort() + "/hook";
    }

    private RequestSpecification provider() {
        return given().auth().preemptive().basic(clientId, clientSecret);
    }

    private RequestSpecification portal() {
        return given().header("Authorization", "Bearer " + portalToken);
    }

    private Map<String, Object> forProvider(Map<String, Object> plaintext) throws Exception {
        JWEObject jwe = new JWEObject(
                new JWEHeader.Builder(JWEAlgorithm.RSA_OAEP_256, EncryptionMethod.A256GCM).keyID(certKid).build(),
                new Payload(objectMapper.writeValueAsString(plaintext)));
        jwe.encrypt(new RSAEncrypter(certKey));
        return Map.of("encryptedPayload", jwe.serialize());
    }

    private static String hmac(String secret, String text) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
    }
}
