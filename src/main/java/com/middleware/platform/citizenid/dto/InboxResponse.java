package com.middleware.platform.citizenid.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What waits for the citizen's answer in the app. */
public record InboxResponse(List<Item> consents) {
    public record Item(UUID consentId, String providerName, String purpose, Instant expiresAt) {}
}
