package com.middleware.platform.citizenid.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/**
 * A phone bound to a citizen: its hardware-backed public key signs every app
 * request and every decision (spec §3.2). At most one device per citizen is
 * {@link DeviceStatus#ACTIVE}.
 */
@Entity
@Table(name = "cid_devices")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CidDevice {

    @Id
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "citizen_id", nullable = false, updatable = false)
    private UUID citizenId;

    /** EC P-256 public key as a JWK. */
    @Column(name = "public_key_jwk", nullable = false, columnDefinition = "text")
    private String publicKeyJwk;

    /** Android Key Attestation chain or iOS App Attest object, as received. */
    @Column(name = "key_attestation", columnDefinition = "mediumtext")
    private String keyAttestation;

    @Enumerated(EnumType.STRING)
    @Column(name = "platform", nullable = false, length = 10)
    private DevicePlatform platform;

    @Enumerated(EnumType.STRING)
    @Column(name = "push_provider", length = 10)
    private PushProvider pushProvider;

    @Column(name = "push_token_enc")
    private byte[] pushTokenEnc;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DeviceStatus status;

    @Column(name = "bound_at", nullable = false, updatable = false)
    private Instant boundAt;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;
}
