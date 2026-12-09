package com.middleware.platform.citizenid.dto;

import java.util.Map;

/** The public key the app encrypts PII to; {@code kid} goes in the JWE header. */
public record AppKeyResponse(String kid, String alg, String enc, Map<String, Object> jwk) {}
