package com.middleware.platform.citizenid.notify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.middleware.platform.citizenid.config.CidPushProperties;
import com.middleware.platform.citizenid.domain.PushProvider;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Firebase Cloud Messaging, HTTP v1 API. Authenticates with a service account: a
 * signed JWT is exchanged for an OAuth access token, cached until shortly before
 * it expires. Each message carries an Android notification and an APNs alert (for
 * an iOS app that registers through FCM), both as localization keys, plus the
 * data {@code type}, {@code id} and {@code messageId}.
 */
@Slf4j
@Component
public class FcmGateway implements PushGateway {

    static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

    private final CidPushProperties props;
    private final ObjectMapper json;
    private final HttpClient http;
    private volatile Account account;
    private volatile String accessToken;
    private volatile Instant accessTokenUntil = Instant.EPOCH;

    record Account(String projectId, String clientEmail, String privateKeyId, PrivateKey privateKey, String tokenUri) {}

    public FcmGateway(CidPushProperties props, ObjectMapper json) {
        this.props = props;
        this.json = json;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(props.connectTimeoutMsOrDefault()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public PushProvider provider() {
        return PushProvider.FCM;
    }

    @Override
    public boolean configured() {
        CidPushProperties.Fcm f = props.fcm();
        return f != null && !(CidPushProperties.blank(f.credentialsFile()) && CidPushProperties.blank(f.credentialsBase64()));
    }

    @Override
    public PushResult send(PushRequest req) {
        try {
            Account acc = account();
            String body = json.writeValueAsString(Map.of("message", message(req)));
            HttpRequest request = HttpRequest.newBuilder(URI.create(props.fcm().baseUrlOrDefault()
                            + "/v1/projects/" + acc.projectId() + "/messages:send"))
                    .timeout(Duration.ofMillis(props.readTimeoutMsOrDefault()))
                    .header("Authorization", "Bearer " + accessToken(acc))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            int code = response.statusCode();
            if (code == 200) {
                return PushResult.sent(json.readTree(response.body()).path("name").asText(null));
            }
            return error(code, response.body());
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return PushResult.retry("Interrupted");
        } catch (Exception ex) {
            return PushResult.retry(ex.getClass().getSimpleName() + (ex.getMessage() == null ? "" : ": " + ex.getMessage()));
        }
    }

    private Map<String, Object> message(PushRequest req) {
        long ttl = Math.max(0, Duration.between(Instant.now(), req.expiresAt()).toSeconds());
        Map<String, Object> notification = new LinkedHashMap<>();
        notification.put("title_loc_key", PushContent.titleKey(req.type()));
        notification.put("body_loc_key", PushContent.bodyKey(req.type()));
        notification.put("channel_id", "yemen_id");
        notification.put("tag", req.refId().toString());

        Map<String, Object> alert = Map.of("title-loc-key", PushContent.titleKey(req.type()),
                "loc-key", PushContent.bodyKey(req.type()));
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("token", req.token());
        message.put("data", data(req));
        message.put("android", Map.of("priority", "HIGH", "ttl", ttl + "s", "notification", notification));
        message.put("apns", Map.of(
                "headers", Map.of("apns-priority", "10", "apns-expiration", Long.toString(req.expiresAt().getEpochSecond())),
                "payload", Map.of("aps", Map.of("alert", alert, "sound", "default"))));
        return message;
    }

    static Map<String, String> data(PushRequest req) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", req.type());
        data.put("id", req.refId().toString());
        data.put("messageId", req.messageId().toString());
        return data;
    }

    /** Maps FCM's error to what the dispatcher does next. */
    private PushResult error(int code, String body) {
        String status = "";
        String errorCode = "";
        try {
            JsonNode err = json.readTree(body).path("error");
            status = err.path("status").asText("");
            for (JsonNode d : err.path("details")) {
                if (d.has("errorCode")) errorCode = d.path("errorCode").asText("");
            }
        } catch (Exception ignored) {
            // not JSON: decided by the status code alone
        }
        String reason = "FCM " + code + (errorCode.isEmpty() ? status.isEmpty() ? "" : " " + status : " " + errorCode);
        if ("UNREGISTERED".equals(errorCode) || "SENDER_ID_MISMATCH".equals(errorCode) || code == 404) {
            return PushResult.invalidToken(reason);
        }
        if (code == 401) {
            accessTokenUntil = Instant.EPOCH;   // fetch a new access token on the retry
            return PushResult.retry(reason);
        }
        if (code == 429 || code >= 500) {
            return PushResult.retry(reason);
        }
        log.error("FCM refused a push: {}", reason);
        return PushResult.failed(reason);
    }

    private String accessToken(Account acc) throws Exception {
        if (accessToken != null && Instant.now().isBefore(accessTokenUntil)) return accessToken;
        synchronized (this) {
            if (accessToken != null && Instant.now().isBefore(accessTokenUntil)) return accessToken;
            Instant now = Instant.now();
            SignedJWT assertion = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).type(JOSEObjectType.JWT).keyID(acc.privateKeyId()).build(),
                    new JWTClaimsSet.Builder()
                            .issuer(acc.clientEmail())
                            .audience(acc.tokenUri())
                            .claim("scope", SCOPE)
                            .issueTime(Date.from(now))
                            .expirationTime(Date.from(now.plusSeconds(3600)))
                            .build());
            assertion.sign(new RSASSASigner(acc.privateKey()));
            String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                    + "&assertion=" + assertion.serialize();
            HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create(acc.tokenUri()))
                            .timeout(Duration.ofMillis(props.readTimeoutMsOrDefault()))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString(form))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("FCM access token refused: HTTP " + response.statusCode());
            }
            JsonNode token = json.readTree(response.body());
            accessToken = token.path("access_token").asText();
            accessTokenUntil = now.plusSeconds(Math.max(60, token.path("expires_in").asLong(3600) - 300));
            return accessToken;
        }
    }

    private Account account() throws Exception {
        if (account != null) return account;
        synchronized (this) {
            if (account != null) return account;
            CidPushProperties.Fcm f = props.fcm();
            JsonNode sa = json.readTree(PemKeys.read(f.credentialsFile(), f.credentialsBase64()));
            String projectId = CidPushProperties.blank(f.projectId()) ? sa.path("project_id").asText() : f.projectId();
            String tokenUri = sa.path("token_uri").asText("https://oauth2.googleapis.com/token");
            account = new Account(projectId, sa.path("client_email").asText(), sa.path("private_key_id").asText(null),
                    PemKeys.pkcs8(sa.path("private_key").asText(), "RSA"), tokenUri);
            log.info("FCM push configured for project {}", projectId);
            return account;
        }
    }
}
