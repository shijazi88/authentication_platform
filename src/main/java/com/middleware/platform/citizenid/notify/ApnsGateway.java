package com.middleware.platform.citizenid.notify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.middleware.platform.citizenid.config.CidPushProperties;
import com.middleware.platform.citizenid.domain.PushProvider;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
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
import java.security.interfaces.ECPrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Apple Push Notification service over HTTP/2 with token authentication: an ES256
 * JWT signed with the team's {@code .p8} key, reused for 40 minutes (Apple accepts
 * one for an hour and refuses refreshes more often than every 20 minutes).
 */
@Slf4j
@Component
public class ApnsGateway implements PushGateway {

    private static final Duration JWT_REUSE = Duration.ofMinutes(40);
    private static final Set<String> INVALID_TOKEN_REASONS =
            Set.of("BadDeviceToken", "Unregistered", "DeviceTokenNotForTopic", "ExpiredToken");

    private final CidPushProperties props;
    private final ObjectMapper json;
    private final HttpClient http;
    private volatile ECPrivateKey key;
    private volatile String jwt;
    private volatile Instant jwtUntil = Instant.EPOCH;

    public ApnsGateway(CidPushProperties props, ObjectMapper json) {
        this.props = props;
        this.json = json;
        this.http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_2)
                .connectTimeout(Duration.ofMillis(props.connectTimeoutMsOrDefault()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public PushProvider provider() {
        return PushProvider.APNS;
    }

    @Override
    public boolean configured() {
        CidPushProperties.Apns a = props.apns();
        return a != null && !CidPushProperties.blank(a.teamId()) && !CidPushProperties.blank(a.keyId())
                && !CidPushProperties.blank(a.bundleId())
                && !(CidPushProperties.blank(a.privateKeyFile()) && CidPushProperties.blank(a.privateKeyBase64()));
    }

    @Override
    public PushResult send(PushRequest req) {
        try {
            CidPushProperties.Apns a = props.apns();
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("aps", Map.of(
                    "alert", Map.of("title-loc-key", PushContent.titleKey(req.type()),
                            "loc-key", PushContent.bodyKey(req.type())),
                    "sound", "default",
                    "thread-id", "yemen_id"));
            payload.putAll(FcmGateway.data(req));
            HttpRequest request = HttpRequest.newBuilder(URI.create(a.baseUrlOrDefault() + "/3/device/"
                            + URLEncoder.encode(req.token(), StandardCharsets.UTF_8)))
                    .timeout(Duration.ofMillis(props.readTimeoutMsOrDefault()))
                    .header("authorization", "bearer " + providerToken(a))
                    .header("apns-topic", a.bundleId())
                    .header("apns-push-type", "alert")
                    .header("apns-priority", "10")
                    .header("apns-expiration", Long.toString(req.expiresAt().getEpochSecond()))
                    .header("apns-id", req.messageId().toString())
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            int code = response.statusCode();
            if (code == 200) {
                return PushResult.sent(response.headers().firstValue("apns-id").orElse(req.messageId().toString()));
            }
            String reason = "";
            try {
                reason = json.readTree(response.body()).path("reason").asText("");
            } catch (Exception ignored) {
                // no JSON body
            }
            String error = "APNs " + code + (reason.isEmpty() ? "" : " " + reason);
            if (code == 410 || INVALID_TOKEN_REASONS.contains(reason)) return PushResult.invalidToken(error);
            if ("ExpiredProviderToken".equals(reason)) {
                jwtUntil = Instant.EPOCH;
                return PushResult.retry(error);
            }
            if (code == 429 || code >= 500) return PushResult.retry(error);
            log.error("APNs refused a push: {}", error);
            return PushResult.failed(error);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return PushResult.retry("Interrupted");
        } catch (Exception ex) {
            return PushResult.retry(ex.getClass().getSimpleName() + (ex.getMessage() == null ? "" : ": " + ex.getMessage()));
        }
    }

    private String providerToken(CidPushProperties.Apns a) throws Exception {
        if (jwt != null && Instant.now().isBefore(jwtUntil)) return jwt;
        synchronized (this) {
            if (jwt != null && Instant.now().isBefore(jwtUntil)) return jwt;
            if (key == null) {
                key = (ECPrivateKey) PemKeys.pkcs8(PemKeys.read(a.privateKeyFile(), a.privateKeyBase64()), "EC");
                log.info("APNs push configured for {} ({})", a.bundleId(), a.baseUrlOrDefault());
            }
            Instant now = Instant.now();
            SignedJWT token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(a.keyId()).build(),
                    new JWTClaimsSet.Builder().issuer(a.teamId()).issueTime(Date.from(now)).build());
            token.sign(new ECDSASigner(key));
            jwt = token.serialize();
            jwtUntil = now.plus(JWT_REUSE);
            return jwt;
        }
    }
}
