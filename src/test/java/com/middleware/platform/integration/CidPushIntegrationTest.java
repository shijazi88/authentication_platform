package com.middleware.platform.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.citizenid.domain.*;
import com.middleware.platform.citizenid.dto.AdminCitizenDetail;
import com.middleware.platform.citizenid.notify.PushSender;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.repo.CidDeviceRepository;
import com.middleware.platform.citizenid.repo.CidPushMessageRepository;
import com.middleware.platform.citizenid.service.CidAdminService;
import com.middleware.platform.connector.spi.ConnectorRequest;
import com.middleware.platform.connector.spi.ConnectorResponse;
import com.middleware.platform.connector.spi.VerificationConnector;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Push notifications (spec §6.3) against stand-ins for Google's OAuth and FCM
 * endpoints and for APNs: service-account and .p8 authentication, payloads with
 * no PII, sending only after commit, dead tokens cleared, temporary errors
 * retried, unconfigured providers skipped, and what support sees.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "platform.connectors.yemen-id.mode=stub",
        "platform.cid.push.retry-delays=PT1S,PT1S",
        "platform.cid.push.sweep-interval=PT1S",
        "platform.cid.push.sweep-initial-delay=PT1S"})
@Import({TestContainersConfig.class, CidPushIntegrationTest.StubMoi.class})
@Testcontainers
class CidPushIntegrationTest {

    static final String CLIENT_EMAIL = "push@test-project.iam.gserviceaccount.com";
    static final String BUNDLE = "ai.motabiq.yemenid.test";

    record Recorded(String path, Map<String, String> headers, String body) {}

    static final KeyPair RSA_KEYS = keyPair("RSA", null);
    static final KeyPair EC_KEYS = keyPair("EC", new ECGenParameterSpec("secp256r1"));
    static final Queue<Recorded> REQUESTS = new ConcurrentLinkedQueue<>();
    static final AtomicInteger TOKEN_CALLS = new AtomicInteger();
    static final Map<String, AtomicInteger> CALLS_PER_TOKEN = new ConcurrentHashMap<>();
    static final ObjectMapper JSON = new ObjectMapper();
    static final HttpServer STUB = startStub();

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

    @DynamicPropertySource
    static void pushServices(DynamicPropertyRegistry registry) throws Exception {
        String base = "http://localhost:" + STUB.getAddress().getPort();
        String serviceAccount = JSON.writeValueAsString(Map.of(
                "type", "service_account", "project_id", "test-project", "private_key_id", "sa-key-1",
                "private_key", pem(RSA_KEYS), "client_email", CLIENT_EMAIL, "token_uri", base + "/token"));
        registry.add("platform.cid.push.fcm.credentials-base64",
                () -> Base64.getEncoder().encodeToString(serviceAccount.getBytes(StandardCharsets.UTF_8)));
        registry.add("platform.cid.push.fcm.base-url", () -> base);
        registry.add("platform.cid.push.apns.team-id", () -> "TEAM123456");
        registry.add("platform.cid.push.apns.key-id", () -> "KEY1234567");
        registry.add("platform.cid.push.apns.bundle-id", () -> BUNDLE);
        registry.add("platform.cid.push.apns.private-key-base64",
                () -> Base64.getEncoder().encodeToString(pem(EC_KEYS).getBytes(StandardCharsets.UTF_8)));
        registry.add("platform.cid.push.apns.base-url", () -> base);
    }

    @LocalServerPort int port;
    @Autowired PushSender push;
    @Autowired CidPushMessageRepository messages;
    @Autowired CidCitizenRepository citizens;
    @Autowired CidDeviceRepository devices;
    @Autowired CidAdminService admin;
    @Autowired EnvelopeEncryptor encryptor;
    @Autowired PepperedHasher hasher;
    @Autowired TransactionTemplate tx;

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
    }

    @Test
    @DisplayName("FCM and APNs get signed, PII-free pushes; the OAuth token is reused; support sees the outcome")
    void androidAndIos() throws Exception {
        // End to end: starting a move to a new phone warns the current (Android, FCM) phone.
        CidTestClient app = new CidTestClient();
        String number = randomNumber();
        app.enroll(number);
        String enrollmentId = given().contentType(ContentType.JSON).body(app.forApp(Map.of("nationalNumber", number)))
                .post("/app/v1/enroll/start").then().statusCode(201).extract().path("enrollmentId");
        CidDevice android = devices.findByCitizenIdAndStatus(
                citizens.findByNationalNumberHash(hasher.hash(number)).orElseThrow().getId(), DeviceStatus.ACTIVE).orElseThrow();
        CidPushMessage sent = await(android.getId());
        assertThat(sent.getStatus()).isEqualTo(PushStatus.SENT);
        assertThat(sent.getProvider()).isEqualTo(PushProvider.FCM);
        assertThat(sent.getProviderMessageId()).startsWith("projects/test-project/messages/");

        Recorded fcm = last("/v1/projects/test-project/messages:send", "fcm-token");
        assertThat(fcm.headers()).containsEntry("authorization", "Bearer stub-access-token");
        JsonNode msg = JSON.readTree(fcm.body()).path("message");
        assertThat(msg.path("data").path("type").asText()).isEqualTo("DEVICE_CHANGE_STARTED");
        assertThat(msg.path("data").path("id").asText()).isEqualTo(enrollmentId);
        assertThat(msg.path("data").path("messageId").asText()).isEqualTo(sent.getId().toString());
        assertThat(msg.path("android").path("priority").asText()).isEqualTo("HIGH");
        assertThat(msg.path("android").path("notification").path("title_loc_key").asText())
                .isEqualTo("yid_push_device_change_started_title");
        assertThat(Long.parseLong(msg.path("android").path("ttl").asText().replace("s", ""))).isBetween(86_000L, 86_400L);
        assertThat(msg.path("apns").path("payload").path("aps").path("alert").path("loc-key").asText())
                .isEqualTo("yid_push_device_change_started_body");
        assertThat(fcm.body()).doesNotContain(number);

        // The service-account assertion is signed with the account's key and asks only for FCM.
        Recorded token = REQUESTS.stream().filter(r -> r.path().equals("/token")).findFirst().orElseThrow();
        String assertion = form(token.body()).get("assertion");
        SignedJWT jwt = SignedJWT.parse(assertion);
        assertThat(jwt.verify(new RSASSAVerifier((RSAPublicKey) RSA_KEYS.getPublic()))).isTrue();
        assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo(CLIENT_EMAIL);
        assertThat(jwt.getJWTClaimsSet().getStringClaim("scope")).isEqualTo("https://www.googleapis.com/auth/firebase.messaging");
        assertThat(jwt.getHeader().getKeyID()).isEqualTo("sa-key-1");

        // iOS through APNs: token auth with the .p8 key.
        CidDevice iphone = device(PushProvider.APNS, "apns-ok");
        UUID challengeId = UUID.randomUUID();
        push.send(iphone, "CHALLENGE", challengeId);
        CidPushMessage apnsSent = await(iphone.getId());
        assertThat(apnsSent.getStatus()).isEqualTo(PushStatus.SENT);
        Recorded apns = last("/3/device/apns-ok", null);
        assertThat(apns.headers()).containsEntry("apns-topic", BUNDLE).containsEntry("apns-push-type", "alert")
                .containsEntry("apns-priority", "10").containsEntry("apns-id", apnsSent.getId().toString());
        SignedJWT providerToken = SignedJWT.parse(apns.headers().get("authorization").substring("bearer ".length()));
        assertThat(providerToken.verify(new ECDSAVerifier((ECPublicKey) EC_KEYS.getPublic()))).isTrue();
        assertThat(providerToken.getHeader().getKeyID()).isEqualTo("KEY1234567");
        assertThat(providerToken.getJWTClaimsSet().getIssuer()).isEqualTo("TEAM123456");
        JsonNode body = JSON.readTree(apns.body());
        assertThat(body.path("aps").path("alert").path("loc-key").asText()).isEqualTo("yid_push_challenge_body");
        assertThat(body.path("type").asText()).isEqualTo("CHALLENGE");
        assertThat(body.path("id").asText()).isEqualTo(challengeId.toString());

        // A second FCM push reuses the cached access token.
        CidDevice second = device(PushProvider.FCM, "fcm-second");
        push.send(second, "CONSENT", UUID.randomUUID());
        assertThat(await(second.getId()).getStatus()).isEqualTo(PushStatus.SENT);
        assertThat(TOKEN_CALLS.get()).isEqualTo(1);

        AdminCitizenDetail detail = admin.citizen(iphone.getCitizenId());
        assertThat(detail.notifications()).singleElement().satisfies(n -> {
            assertThat(n.type()).isEqualTo("CHALLENGE");
            assertThat(n.provider()).isEqualTo("APNS");
            assertThat(n.status()).isEqualTo("SENT");
        });
        assertThat(detail.devices()).singleElement().satisfies(d -> assertThat(d.hasPushToken()).isTrue());
    }

    @Test
    @DisplayName("dead tokens are cleared, temporary errors retried, unconfigured or tokenless pushes skipped, rollbacks send nothing")
    void failuresAndRetries() throws Exception {
        CidDevice deadAndroid = device(PushProvider.FCM, "fcm-dead");
        push.send(deadAndroid, "CONSENT", UUID.randomUUID());
        CidPushMessage dead = await(deadAndroid.getId());
        assertThat(dead.getStatus()).isEqualTo(PushStatus.FAILED);
        assertThat(dead.getLastError()).contains("UNREGISTERED");
        assertThat(devices.findById(deadAndroid.getId()).orElseThrow().getPushTokenEnc()).isNull();
        assertThat(admin.citizen(deadAndroid.getCitizenId()).devices().get(0).hasPushToken()).isFalse();

        CidDevice goneIphone = device(PushProvider.APNS, "apns-gone");
        push.send(goneIphone, "CHALLENGE", UUID.randomUUID());
        CidPushMessage gone = await(goneIphone.getId());
        assertThat(gone.getStatus()).isEqualTo(PushStatus.FAILED);
        assertThat(gone.getLastError()).isEqualTo("APNs 410 Unregistered");
        assertThat(devices.findById(goneIphone.getId()).orElseThrow().getPushTokenEnc()).isNull();

        CidDevice flaky = device(PushProvider.FCM, "fcm-flaky");
        push.send(flaky, "CONSENT", UUID.randomUUID());
        CidPushMessage retried = await(flaky.getId());
        assertThat(retried.getStatus()).isEqualTo(PushStatus.SENT);
        assertThat(retried.getAttempts()).isEqualTo(2);   // 503, then accepted

        CidDevice huawei = device(PushProvider.HMS, "hms-token");
        push.send(huawei, "CONSENT", UUID.randomUUID());
        CidPushMessage hms = await(huawei.getId());
        assertThat(hms.getStatus()).isEqualTo(PushStatus.SKIPPED);
        assertThat(hms.getLastError()).isEqualTo("HMS push is not configured");

        CidDevice noToken = device(PushProvider.FCM, null);
        push.send(noToken, "CONSENT", UUID.randomUUID());
        assertThat(await(noToken.getId()).getStatus()).isEqualTo(PushStatus.SKIPPED);

        // Sent only after commit: a rolled-back request leaves no push and calls nobody.
        CidDevice rolledBack = device(PushProvider.FCM, "fcm-rollback");
        tx.executeWithoutResult(status -> {
            push.send(rolledBack, "CONSENT", UUID.randomUUID());
            status.setRollbackOnly();
        });
        Thread.sleep(1_500);
        assertThat(messages.findByDeviceIdOrderByCreatedAtDesc(rolledBack.getId())).isEmpty();
        assertThat(CALLS_PER_TOKEN).doesNotContainKey("fcm-rollback");
    }

    // ------------------------------------------------------------- helpers

    private CidDevice device(PushProvider provider, String token) {
        Instant now = Instant.now();
        String number = randomNumber();
        CidCitizen citizen = citizens.saveAndFlush(CidCitizen.builder()
                .nationalNumberHash(hasher.hash(number))
                .nationalNumberEnc(encryptor.encrypt(number, "cid_citizens.national_number"))
                .status(CitizenStatus.ACTIVE).enrollmentLevel(EnrollmentLevel.DOC_FINGER)
                .enrolledAt(now).createdAt(now).updatedAt(now).build());
        return devices.saveAndFlush(CidDevice.builder().citizenId(citizen.getId()).publicKeyJwk("{}")
                .platform(provider == PushProvider.APNS ? DevicePlatform.IOS : DevicePlatform.ANDROID)
                .pushProvider(provider).pushTokenEnc(encryptor.encrypt(token, "cid_devices.push_token"))
                .status(DeviceStatus.ACTIVE).boundAt(now).lastSeenAt(now).build());
    }

    /** Waits until the device's latest push is settled (not PENDING / SENDING). */
    private CidPushMessage await(UUID deviceId) throws InterruptedException {
        long until = System.currentTimeMillis() + 15_000;
        while (System.currentTimeMillis() < until) {
            List<CidPushMessage> rows = messages.findByDeviceIdOrderByCreatedAtDesc(deviceId);
            if (!rows.isEmpty() && rows.get(0).getStatus() != PushStatus.PENDING
                    && rows.get(0).getStatus() != PushStatus.SENDING) {
                return rows.get(0);
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Push to device " + deviceId + " did not settle");
    }

    private static Recorded last(String path, String fcmToken) {
        return REQUESTS.stream()
                .filter(r -> r.path().equals(path))
                .filter(r -> fcmToken == null || r.body().contains("\"token\":\"" + fcmToken + "\""))
                .reduce((a, b) -> b).orElseThrow(() -> new AssertionError("No request to " + path));
    }

    private static Map<String, String> form(String body) {
        Map<String, String> out = new HashMap<>();
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=", 2);
            out.put(kv[0], URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
        }
        return out;
    }

    /** Stand-in for oauth2.googleapis.com, fcm.googleapis.com and api.push.apple.com (wildcard bind: see webhook test). */
    private static HttpServer startStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
            server.createContext("/token", ex -> {
                record(ex);
                TOKEN_CALLS.incrementAndGet();
                respond(ex, 200, "{\"access_token\":\"stub-access-token\",\"expires_in\":3600,\"token_type\":\"Bearer\"}", null);
            });
            server.createContext("/v1/projects/", ex -> {
                Recorded r = record(ex);
                String token = JSON.readTree(r.body()).path("message").path("token").asText();
                int call = CALLS_PER_TOKEN.computeIfAbsent(token, k -> new AtomicInteger()).incrementAndGet();
                if (token.equals("fcm-dead")) {
                    respond(ex, 404, "{\"error\":{\"code\":404,\"status\":\"NOT_FOUND\",\"details\":[{\"@type\":"
                            + "\"type.googleapis.com/google.firebase.fcm.v1.FcmError\",\"errorCode\":\"UNREGISTERED\"}]}}", null);
                } else if (token.equals("fcm-flaky") && call == 1) {
                    respond(ex, 503, "{\"error\":{\"code\":503,\"status\":\"UNAVAILABLE\"}}", null);
                } else {
                    respond(ex, 200, "{\"name\":\"projects/test-project/messages/0:" + call + "\"}", null);
                }
            });
            server.createContext("/3/device/", ex -> {
                Recorded r = record(ex);
                String token = r.path().substring("/3/device/".length());
                CALLS_PER_TOKEN.computeIfAbsent(token, k -> new AtomicInteger()).incrementAndGet();
                if (token.equals("apns-gone")) {
                    respond(ex, 410, "{\"reason\":\"Unregistered\",\"timestamp\":1765270992000}", null);
                } else {
                    respond(ex, 200, "", r.headers().get("apns-id"));
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Recorded record(HttpExchange ex) throws IOException {
        Map<String, String> headers = new HashMap<>();
        ex.getRequestHeaders().forEach((k, v) -> headers.put(k.toLowerCase(Locale.ROOT), v.get(0)));
        Recorded r = new Recorded(ex.getRequestURI().getPath(), headers,
                new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        REQUESTS.add(r);
        return r;
    }

    private static void respond(HttpExchange ex, int code, String body, String apnsId) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        if (apnsId != null) ex.getResponseHeaders().add("apns-id", apnsId);
        ex.sendResponseHeaders(code, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) ex.getResponseBody().write(bytes);
        ex.close();
    }

    private static KeyPair keyPair(String algorithm, ECGenParameterSpec spec) {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance(algorithm);
            if (spec != null) gen.initialize(spec);
            else gen.initialize(2048);
            return gen.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String pem(KeyPair keys) {
        return "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(keys.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
    }

    private static String randomNumber() {
        return String.format("%012d", ThreadLocalRandom.current().nextLong(1_000_000_000_000L));
    }
}
