package com.middleware.platform.webhook.api;

import com.middleware.platform.iam.security.CurrentTenant;
import com.middleware.platform.webhook.dto.CreateWebhookRequest;
import com.middleware.platform.webhook.dto.WebhookDeliveryResponse;
import com.middleware.platform.webhook.dto.WebhookEndpointResponse;
import com.middleware.platform.webhook.service.WebhookService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * The service provider manages its own webhooks in the client portal: register
 * a URL (the signing secret is shown once), rotate the secret, send a test,
 * see deliveries and resend a dead one.
 */
@RestController
@RequestMapping("/portal-api/webhooks")
@RequiredArgsConstructor
public class WebhookPortalController {

    private final WebhookService webhooks;

    @GetMapping
    public List<WebhookEndpointResponse> list() {
        return webhooks.list(CurrentTenant.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WebhookEndpointResponse create(@Valid @RequestBody CreateWebhookRequest req) {
        return webhooks.create(CurrentTenant.id(), req.url(), req.events(), CurrentTenant.email());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable UUID id) {
        webhooks.deactivate(CurrentTenant.id(), id);
    }

    @PostMapping("/{id}/rotate-secret")
    public WebhookEndpointResponse rotateSecret(@PathVariable UUID id) {
        return webhooks.rotateSecret(CurrentTenant.id(), id);
    }

    @PostMapping("/{id}/test")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void test(@PathVariable UUID id) {
        webhooks.sendTest(CurrentTenant.id(), id);
    }

    @GetMapping("/{id}/deliveries")
    public List<WebhookDeliveryResponse> deliveries(@PathVariable UUID id) {
        return webhooks.deliveries(CurrentTenant.id(), id);
    }

    @PostMapping("/deliveries/{deliveryId}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void retry(@PathVariable UUID deliveryId) {
        webhooks.retry(CurrentTenant.id(), deliveryId);
    }
}
