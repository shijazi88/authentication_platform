package com.middleware.platform.citizenid.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * A service provider asks the citizen to confirm an action (spec §3.6, §4.4).
 * The steps live in {@link CidChallengeStep}; they run in order.
 */
@Entity
@Table(name = "cid_challenges")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CidChallenge {

    @Id
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "credential_id", nullable = false, updatable = false)
    private UUID credentialId;

    @Column(name = "citizen_id", nullable = false, updatable = false)
    private UUID citizenId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 30)
    private ActionType actionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "requested_method", length = 10)
    private VerificationMethod requestedMethod;

    /** True when the policy asked for more than the provider did. */
    @Column(name = "policy_raised", nullable = false)
    private boolean policyRaised;

    /** What the citizen is shown: amount, currency, recipient (masked by the provider), note. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "display_payload", nullable = false, columnDefinition = "json")
    private Map<String, String> displayPayload;

    @Column(name = "display_hash", nullable = false, length = 64)
    private String displayHash;

    @Column(name = "provider_reference", length = 64)
    private String providerReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ChallengeStatus status;

    @Column(name = "current_step", nullable = false)
    private int currentStep;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
