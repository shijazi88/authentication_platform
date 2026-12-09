package com.middleware.platform.citizenid.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/**
 * A person enrolled in the Yemen ID app. The national number is stored
 * envelope-encrypted and found by its peppered hash; no identity data or
 * biometrics are kept (spec §3.1).
 */
@Entity
@Table(name = "cid_citizens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CidCitizen {

    @Id
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "national_number_hash", nullable = false, updatable = false, length = 64)
    private String nationalNumberHash;

    @Column(name = "national_number_enc", nullable = false)
    private byte[] nationalNumberEnc;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CitizenStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "enrollment_level", nullable = false, length = 20)
    private EnrollmentLevel enrollmentLevel;

    /** Request id of the MOI match made at enrollment; find the raw call in the MOI call log. */
    @Column(name = "moi_request_id")
    private UUID moiRequestId;

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_check_result", length = 20)
    private DocCheckResult docCheckResult;

    @Column(name = "enrolled_at")
    private Instant enrolledAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
