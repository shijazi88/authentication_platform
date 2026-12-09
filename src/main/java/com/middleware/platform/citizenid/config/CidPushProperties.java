package com.middleware.platform.citizenid.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * Push notifications to the Yemen ID app (docs/YEMEN_ID_DEVELOPER_SPEC.md §6.3).
 * A provider without credentials is "not configured": its pushes are recorded as
 * SKIPPED and the app still sees every request in {@code GET /app/v1/inbox}.
 *
 * @param requestTtlSeconds consent and confirmation pushes are not sent after this
 * @param noticeTtlSeconds  security notices (move to a new phone) live longer
 * @param retryDelays       waits between attempts on temporary errors; then FAILED
 * @param retentionDays     push records kept for support, then deleted
 */
@ConfigurationProperties(prefix = "platform.cid.push")
public record CidPushProperties(
        Integer requestTtlSeconds,
        Integer noticeTtlSeconds,
        List<Duration> retryDelays,
        Integer retentionDays,
        Integer connectTimeoutMs,
        Integer readTimeoutMs,
        Fcm fcm,
        Apns apns
) {
    public int requestTtlSecondsOrDefault() { return requestTtlSeconds == null ? 600 : requestTtlSeconds; }
    public int noticeTtlSecondsOrDefault() { return noticeTtlSeconds == null ? 86_400 : noticeTtlSeconds; }
    public List<Duration> retryDelaysOrDefault() {
        return retryDelays == null || retryDelays.isEmpty()
                ? List.of(Duration.ofSeconds(5), Duration.ofSeconds(20), Duration.ofMinutes(1)) : retryDelays;
    }
    public int retentionDaysOrDefault() { return retentionDays == null ? 30 : retentionDays; }
    public int connectTimeoutMsOrDefault() { return connectTimeoutMs == null ? 5_000 : connectTimeoutMs; }
    public int readTimeoutMsOrDefault() { return readTimeoutMs == null ? 10_000 : readTimeoutMs; }

    /**
     * Firebase Cloud Messaging (HTTP v1). The service-account JSON comes from a mounted
     * file or base64; {@code projectId} defaults to the one in the JSON.
     */
    public record Fcm(String projectId, String credentialsFile, String credentialsBase64, String baseUrl) {
        public String baseUrlOrDefault() { return blank(baseUrl) ? "https://fcm.googleapis.com" : baseUrl; }
    }

    /**
     * Apple Push Notification service with token auth: the {@code .p8} key from a mounted
     * file or base64, its key id, the team id and the app's bundle id (the topic).
     */
    public record Apns(String teamId, String keyId, String bundleId, String privateKeyFile, String privateKeyBase64,
                       String environment, String baseUrl) {
        public String baseUrlOrDefault() {
            if (!blank(baseUrl)) return baseUrl;
            return "sandbox".equalsIgnoreCase(environment)
                    ? "https://api.sandbox.push.apple.com" : "https://api.push.apple.com";
        }
    }

    public static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
