package com.middleware.platform.webhook.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Webhook delivery settings. Null values fall back to the safe defaults below.
 *
 * @param requireHttps          refuse http:// URLs (dev/test may allow them)
 * @param allowPrivateTargets   allow private, loopback and link-local addresses — never in production:
 *                              the servers sit on the MOI VPN and the Docker network
 * @param connectTimeoutMs      TCP connect timeout per attempt
 * @param readTimeoutMs         whole-request timeout per attempt
 * @param maxEndpointsPerTenant active endpoints a provider may register
 */
@ConfigurationProperties(prefix = "platform.webhooks")
public record WebhookProperties(
        Boolean requireHttps,
        Boolean allowPrivateTargets,
        Integer connectTimeoutMs,
        Integer readTimeoutMs,
        Integer maxEndpointsPerTenant
) {
    public boolean requireHttpsOrDefault() { return requireHttps == null || requireHttps; }
    public boolean allowPrivateTargetsOrDefault() { return allowPrivateTargets != null && allowPrivateTargets; }
    public int connectTimeoutMsOrDefault() { return connectTimeoutMs == null ? 5_000 : connectTimeoutMs; }
    public int readTimeoutMsOrDefault() { return readTimeoutMs == null ? 10_000 : readTimeoutMs; }
    public int maxEndpointsPerTenantOrDefault() { return maxEndpointsPerTenant == null ? 3 : maxEndpointsPerTenant; }
}
