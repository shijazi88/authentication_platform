package com.middleware.platform.citizenid.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/**
 * The built-in authenticator for one (service provider, citizen) pair (spec
 * §3.5, §4.3). The QR holds only a one-time token; the TOTP secret is made
 * when the app claims the token and goes straight to the device.
 */
@Entity
@Table(name = "cid_otp_bindings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CidOtpBinding {

    @Id
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "citizen_id", nullable = false, updatable = false)
    private UUID citizenId;

    @Column(name = "consent_id", nullable = false, updatable = false)
    private UUID consentId;

    @Column(name = "device_id")
    private UUID deviceId;

    @Column(name = "secret_enc")
    private byte[] secretEnc;

    @Column(name = "binding_token_hash", nullable = false, updatable = false, length = 64)
    private String bindingTokenHash;

    /** Kept only until claimed or expired, so a polling provider can show the QR again. */
    @Column(name = "binding_token_enc")
    private byte[] bindingTokenEnc;

    @Column(name = "token_expires_at", nullable = false)
    private Instant tokenExpiresAt;

    @Column(name = "token_claimed_at")
    private Instant tokenClaimedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BindingStatus status;

    /** TOTP time step of the last accepted code; older or equal steps are refused (replay). */
    @Column(name = "last_used_step")
    private Long lastUsedStep;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
