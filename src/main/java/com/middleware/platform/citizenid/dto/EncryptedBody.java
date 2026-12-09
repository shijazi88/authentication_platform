package com.middleware.platform.citizenid.dto;

/** A JWE (RSA-OAEP-256 + A256GCM) made with the key from {@code GET /app/v1/crypto/key}. */
public record EncryptedBody(String encryptedPayload) {}
