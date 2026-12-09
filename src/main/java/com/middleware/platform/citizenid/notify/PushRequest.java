package com.middleware.platform.citizenid.notify;

import java.time.Instant;
import java.util.UUID;

/** What a gateway sends: no PII, only the type, the id the app fetches and a message id to dedupe on. */
public record PushRequest(UUID messageId, String type, UUID refId, String token, Instant expiresAt) {}
