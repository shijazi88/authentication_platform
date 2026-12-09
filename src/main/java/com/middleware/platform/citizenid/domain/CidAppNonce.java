package com.middleware.platform.citizenid.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** A nonce already used by a device-signed app request (spec §3.8). Rows are purged once expired. */
@Entity
@Table(name = "cid_app_nonces")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CidAppNonce {

    @Id
    @Column(name = "nonce", nullable = false, updatable = false, length = 64)
    private String nonce;

    @Column(name = "device_id", nullable = false, updatable = false)
    private UUID deviceId;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;
}
