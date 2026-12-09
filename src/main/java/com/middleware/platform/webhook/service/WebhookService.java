package com.middleware.platform.webhook.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.middleware.platform.common.util.Ids;
import com.middleware.platform.webhook.domain.DeliveryStatus;
import com.middleware.platform.webhook.domain.WebhookDelivery;
import com.middleware.platform.webhook.domain.WebhookEndpoint;
import com.middleware.platform.webhook.domain.WebhookEvents;
import com.middleware.platform.webhook.dto.WebhookDeliveryResponse;
import com.middleware.platform.webhook.dto.WebhookEndpointResponse;
import com.middleware.platform.webhook.repo.WebhookDeliveryRepository;
import com.middleware.platform.webhook.repo.WebhookEndpointRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

/**
 * Webhooks to service providers (spec §5.4): endpoint management and event
 * publishing. {@link #publish} writes one delivery row per subscribed
 * endpoint inside the caller's transaction, so an event exists exactly when
 * the change it reports was committed; {@link WebhookDispatcher} sends it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    private static final int DELIVERY_PAGE = 50;

    private final WebhookEndpointRepository endpoints;
    private final WebhookDeliveryRepository deliveries;
    private final WebhookUrlGuard guard;
    private final WebhookProperties props;
    private final ObjectMapper objectMapper;
    private final SecureRandom random = new SecureRandom();

    // ------------------------------------------------------------ publish

    /** Queues {@code type} for every active endpoint of the provider that wants it. Data must hold no PII. */
    @Transactional
    public void publish(UUID tenantId, String type, Map<String, Object> data) {
        List<WebhookEndpoint> targets = endpoints.findByTenantIdAndActiveTrue(tenantId).stream()
                .filter(e -> e.wants(type))
                .toList();
        if (targets.isEmpty()) return;
        UUID eventId = Ids.uuidV7();
        Instant now = Instant.now();
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", eventId.toString());
        event.put("type", type);
        event.put("createdAt", now.toString());
        event.put("data", data);
        String payload;
        try {
            payload = objectMapper.writeValueAsString(event);
        } catch (Exception e) {
            log.error("Webhook event {} could not be serialised", type, e);
            return;
        }
        for (WebhookEndpoint endpoint : targets) {
            deliveries.save(WebhookDelivery.builder()
                    .endpointId(endpoint.getId())
                    .tenantId(tenantId)
                    .eventId(eventId)
                    .eventType(type)
                    .payload(payload)
                    .status(DeliveryStatus.PENDING)
                    .nextRetryAt(now)
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
        }
    }

    // --------------------------------------------------------- management

    @Transactional
    public WebhookEndpointResponse create(UUID tenantId, String url, List<String> events, String createdBy) {
        guard.check(url);
        List<String> wanted = events == null ? List.of() : List.copyOf(new LinkedHashSet<>(events));
        for (String e : wanted) {
            if (!WebhookEvents.ALL.contains(e)) {
                throw new ApplicationException(ErrorCode.VALIDATION_FAILED, "Unknown event type: " + e);
            }
        }
        if (endpoints.countByTenantIdAndActiveTrue(tenantId) >= props.maxEndpointsPerTenantOrDefault()) {
            throw new ApplicationException(ErrorCode.CONFLICT,
                    "At most " + props.maxEndpointsPerTenantOrDefault() + " active webhook endpoints are allowed");
        }
        Instant now = Instant.now();
        String secret = newSecret();
        WebhookEndpoint endpoint = endpoints.save(WebhookEndpoint.builder()
                .tenantId(tenantId)
                .url(url.trim())
                .secret(secret)
                .events(wanted.isEmpty() ? null : wanted)
                .active(true)
                .createdBy(createdBy)
                .createdAt(now)
                .updatedAt(now)
                .build());
        return view(endpoint, secret);
    }

    @Transactional(readOnly = true)
    public List<WebhookEndpointResponse> list(UUID tenantId) {
        return endpoints.findByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(e -> view(e, null)).toList();
    }

    @Transactional
    public void deactivate(UUID tenantId, UUID endpointId) {
        WebhookEndpoint e = own(tenantId, endpointId);
        e.setActive(false);
        e.setUpdatedAt(Instant.now());
    }

    /** A new secret, shown once; the old one stops working immediately. */
    @Transactional
    public WebhookEndpointResponse rotateSecret(UUID tenantId, UUID endpointId) {
        WebhookEndpoint e = own(tenantId, endpointId);
        String secret = newSecret();
        e.setSecret(secret);
        e.setUpdatedAt(Instant.now());
        return view(e, secret);
    }

    /** Queues a {@code webhook.test} event for one endpoint. */
    @Transactional
    public void sendTest(UUID tenantId, UUID endpointId) {
        WebhookEndpoint e = own(tenantId, endpointId);
        if (!e.isActive()) throw new ApplicationException(ErrorCode.CONFLICT, "This endpoint is disabled");
        Instant now = Instant.now();
        UUID eventId = Ids.uuidV7();
        String payload;
        try {
            payload = objectMapper.writeValueAsString(Map.of("eventId", eventId.toString(), "type", WebhookEvents.TEST,
                    "createdAt", now.toString(), "data", Map.of("message", "Test event from Motabiq")));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
        deliveries.save(WebhookDelivery.builder().endpointId(e.getId()).tenantId(tenantId).eventId(eventId)
                .eventType(WebhookEvents.TEST).payload(payload).status(DeliveryStatus.PENDING)
                .nextRetryAt(now).createdAt(now).updatedAt(now).build());
    }

    @Transactional(readOnly = true)
    public List<WebhookDeliveryResponse> deliveries(UUID tenantId, UUID endpointId) {
        own(tenantId, endpointId);
        return deliveries.findByEndpointIdOrderByCreatedAtDesc(endpointId, PageRequest.of(0, DELIVERY_PAGE)).stream()
                .map(d -> new WebhookDeliveryResponse(d.getId(), d.getEventId(), d.getEventType(), d.getStatus().name(),
                        d.getAttempts(), d.getResponseCode(), d.getLastError(), d.getNextRetryAt(),
                        d.getCreatedAt(), d.getDeliveredAt()))
                .toList();
    }

    /** Sends a dead (or pending) delivery again now, with a fresh set of retries. */
    @Transactional
    public void retry(UUID tenantId, UUID deliveryId) {
        WebhookDelivery d = deliveries.findByIdAndTenantId(deliveryId, tenantId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Delivery not found"));
        if (d.getStatus() == DeliveryStatus.DELIVERED) {
            throw new ApplicationException(ErrorCode.CONFLICT, "This delivery already succeeded");
        }
        d.setStatus(DeliveryStatus.PENDING);
        d.setAttempts(0);
        d.setNextRetryAt(Instant.now());
        d.setUpdatedAt(Instant.now());
    }

    private WebhookEndpoint own(UUID tenantId, UUID endpointId) {
        return endpoints.findByIdAndTenantId(endpointId, tenantId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Webhook endpoint not found"));
    }

    private String newSecret() {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        return "whsec_" + Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    private static WebhookEndpointResponse view(WebhookEndpoint e, String secret) {
        return new WebhookEndpointResponse(e.getId(), e.getUrl(), e.getEvents(), e.isActive(), e.getCreatedBy(),
                e.getCreatedAt(), secret);
    }
}
