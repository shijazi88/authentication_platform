package com.middleware.platform.citizenid.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/**
 * One enrollment session: start → document → fingerprint → device (spec §4.1).
 * The app proves it owns the session with a token shown once at start; only
 * the token's SHA-256 is stored.
 */
@Entity
@Table(name = "cid_enrollments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CidEnrollment {

    @Id
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /** Null once the citizen was removed because the enrollment was never finished (V36). */
    @Column(name = "citizen_id", updatable = false)
    private UUID citizenId;

    /** XXXX-XXXX-1234, kept when the citizen is removed so the admin list can still show it. */
    @Column(name = "masked_number", length = 20)
    private String maskedNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 20)
    @Builder.Default
    private EnrollmentKind kind = EnrollmentKind.ENROLLMENT;

    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EnrollmentStatus status;

    @Column(name = "document_id")
    private UUID documentId;

    @Column(name = "document_attempts", nullable = false)
    private int documentAttempts;

    /** MOI calls made by this enrollment; summed per citizen over 24 h for the attempt limit. */
    @Column(name = "fingerprint_attempts", nullable = false)
    private int fingerprintAttempts;

    @Column(name = "moi_request_id")
    private UUID moiRequestId;

    @Column(name = "failure_reason", length = 40)
    private String failureReason;

    @Column(name = "client_ip", length = 64)
    private String clientIp;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;
}
