package com.middleware.platform.webhook.api;

import com.middleware.platform.webhook.dto.WebhookDeliveryResponse;
import com.middleware.platform.webhook.dto.WebhookEndpointResponse;
import com.middleware.platform.webhook.service.WebhookService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Read-only view of a provider's webhooks for the support team (never shows secrets). */
@RestController
@RequestMapping("/admin/tenants/{tenantId}/webhooks")
@RequiredArgsConstructor
public class WebhookAdminController {

    private final WebhookService webhooks;

    @GetMapping
    public List<WebhookEndpointResponse> list(@PathVariable UUID tenantId) {
        return webhooks.list(tenantId);
    }

    @GetMapping("/{id}/deliveries")
    public List<WebhookDeliveryResponse> deliveries(@PathVariable UUID tenantId, @PathVariable UUID id) {
        return webhooks.deliveries(tenantId, id);
    }
}
