package com.middleware.platform.citizenid.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Platform RSA key pair the app encrypts PII to (JWE RSA-OAEP-256 + A256GCM).
 * Cloudflare ends TLS in front of the platform, so PII travels encrypted
 * end to end. The private key is stored envelope-encrypted.
 */
@Entity
@Table(name = "cid_app_keys")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CidAppKey {

    @Id
    @Column(name = "kid", nullable = false, updatable = false, length = 64)
    private String kid;

    @Column(name = "public_jwk", nullable = false, columnDefinition = "text")
    private String publicJwk;

    @Column(name = "private_key_enc", nullable = false)
    private byte[] privateKeyEnc;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private AppKeyStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "retired_at")
    private Instant retiredAt;
}
