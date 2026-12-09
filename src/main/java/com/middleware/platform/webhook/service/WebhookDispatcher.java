package com.middleware.platform.webhook.service;

import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.webhook.domain.DeliveryStatus;
import com.middleware.platform.webhook.domain.WebhookDelivery;
import com.middleware.platform.webhook.domain.WebhookEndpoint;
import com.middleware.platform.webhook.repo.WebhookDeliveryRepository;
import com.middleware.platform.webhook.repo.WebhookEndpointRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

/**
 * Sends due webhook deliveries (spec §5.4). Each request is signed:
 * <pre>
 * X-Motabiq-Event:     consent.approved
 * X-Motabiq-Event-Id:  {eventId}
 * X-Motabiq-Timestamp: {unix seconds}
 * X-Motabiq-Signature: v1=hex(HMAC-SHA256(secret, timestamp + "." + body))
 * </pre>
 * A 2xx answer is delivered. Anything else is retried after 1 m, 5 m, 15 m,
 * 1 h and 6 h, then the delivery is DEAD and can be resent from the portal.
 * Redirects are never followed. With more than one server a delivery may be
 * sent twice; receivers dedupe on the event id.
 */
@Slf4j
@Component
public class WebhookDispatcher {

    static final List<Duration> RETRY_DELAYS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(15), Duration.ofHours(1), Duration.ofHours(6));
    private static final int BATCH = 50;

    private final WebhookDeliveryRepository deliveries;
    private final WebhookEndpointRepository endpoints;
    private final WebhookUrlGuard guard;
    private final WebhookProperties props;
    private final HttpClient http;

    public WebhookDispatcher(WebhookDeliveryRepository deliveries, WebhookEndpointRepository endpoints,
                             WebhookUrlGuard guard, WebhookProperties props) {
        this.deliveries = deliveries;
        this.endpoints = endpoints;
        this.guard = guard;
        this.props = props;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(props.connectTimeoutMsOrDefault()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** Not transactional on purpose: HTTP calls must not hold a database connection. */
    @Scheduled(fixedDelayString = "${platform.webhooks.dispatch-interval:PT5S}",
            initialDelayString = "${platform.webhooks.dispatch-initial-delay:PT10S}")
    public int dispatchDue() {
        List<WebhookDelivery> due = deliveries.findByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAt(
                DeliveryStatus.PENDING, Instant.now(), PageRequest.of(0, BATCH));
        due.forEach(this::send);
        return due.size();
    }

    void send(WebhookDelivery d) {
        WebhookEndpoint endpoint = endpoints.findById(d.getEndpointId()).orElse(null);
        Instant now = Instant.now();
        if (endpoint == null || !endpoint.isActive()) {
            d.setStatus(DeliveryStatus.DEAD);
            d.setLastError("Endpoint disabled");
            d.setUpdatedAt(now);
            deliveries.save(d);
            return;
        }
        d.setAttempts(d.getAttempts() + 1);
        Integer code = null;
        String error;
        try {
            URI uri = guard.check(endpoint.getUrl());
            long ts = now.getEpochSecond();
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofMillis(props.readTimeoutMsOrDefault()))
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "Motabiq-Webhooks/1")
                    .header("X-Motabiq-Event", d.getEventType())
                    .header("X-Motabiq-Event-Id", d.getEventId().toString())
                    .header("X-Motabiq-Timestamp", Long.toString(ts))
                    .header("X-Motabiq-Signature", "v1=" + sign(endpoint.getSecret(), ts, d.getPayload()))
                    .POST(HttpRequest.BodyPublishers.ofString(d.getPayload(), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
            code = response.statusCode();
            error = code >= 200 && code < 300 ? null : "HTTP " + code;
        } catch (ApplicationException refused) {
            error = refused.getMessage();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            error = "Interrupted";
        } catch (Exception ex) {
            error = ex.getClass().getSimpleName() + (ex.getMessage() == null ? "" : ": " + ex.getMessage());
        }

        d.setResponseCode(code);
        d.setUpdatedAt(Instant.now());
        if (error == null) {
            d.setStatus(DeliveryStatus.DELIVERED);
            d.setDeliveredAt(Instant.now());
            d.setNextRetryAt(null);
            d.setLastError(null);
        } else {
            d.setLastError(error.length() > 500 ? error.substring(0, 500) : error);
            if (d.getAttempts() > RETRY_DELAYS.size()) {
                d.setStatus(DeliveryStatus.DEAD);
                d.setNextRetryAt(null);
                log.warn("Webhook {} to endpoint {} is dead after {} attempts: {}",
                        d.getEventType(), d.getEndpointId(), d.getAttempts(), error);
            } else {
                d.setNextRetryAt(Instant.now().plus(RETRY_DELAYS.get(d.getAttempts() - 1)));
            }
        }
        deliveries.save(d);
    }

    static String sign(String secret, long timestamp, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 failed", e);
        }
    }
}
