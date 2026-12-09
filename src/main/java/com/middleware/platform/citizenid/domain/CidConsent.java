package com.middleware.platform.citizenid.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A service provider's request for the citizen to approve sharing their
 * identity (spec §3.4, §4.2). The provider's wallet is held at creation and
 * refunded unless the citizen approves.
 */
@Entity
@Table(name = "cid_consents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CidConsent {

    @Id
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /** The service provider (tenant). */
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "credential_id", nullable = false, updatable = false)
    private UUID credentialId;

    @Column(name = "citizen_id", nullable = false, updatable = false)
    private UUID citizenId;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 30)
    private ConsentPurpose purpose;

    @Column(name = "provider_reference", length = 64)
    private String providerReference;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "requested_fields", columnDefinition = "json")
    private List<String> requestedFields;

    /** SHA-256 of what the citizen is shown; the device signs it with the decision. */
    @Column(name = "display_hash", nullable = false, length = 64)
    private String displayHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ConsentStatus status;

    @Column(name = "reject_reason", length = 30)
    private String rejectReason;

    @Column(name = "transaction_id", nullable = false, updatable = false)
    private UUID transactionId;

    @Column(name = "unit_price_minor", nullable = false, updatable = false)
    private long unitPriceMinor;

    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "biometric_attempts", nullable = false)
    private int biometricAttempts;

    @Column(name = "approval_signature", columnDefinition = "text")
    private String approvalSignature;

    @Column(name = "approval_device_id")
    private UUID approvalDeviceId;

    @Column(name = "approval_method", length = 20)
    private String approvalMethod;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "fields_released", columnDefinition = "json")
    private List<String> fieldsReleased;

    /** Projected MOI identity, envelope-encrypted; purged a short time after the decision. */
    @Column(name = "identity_enc", columnDefinition = "mediumblob")
    private byte[] identityEnc;

    @Column(name = "identity_purged_at")
    private Instant identityPurgedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
