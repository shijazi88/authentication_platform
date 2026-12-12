package com.middleware.platform.citizenid.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * One fingerprint sent by the app and what became of it: the quality check's figures and MOI's
 * answer (V35). Support reads these to follow an enrollment or a request; the image is never kept.
 */
@Entity
@Table(name = "cid_fingerprint_checks")
@Getter
@Setter
@NoArgsConstructor
public class CidFingerprintCheck {

    /** Flows a fingerprint is sent in. */
    public static final String ENROLLMENT = "ENROLLMENT", DEVICE_CHANGE = "DEVICE_CHANGE",
            CONSENT = "CONSENT", CHALLENGE = "CHALLENGE";

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "flow", nullable = false, updatable = false, length = 20)
    private String flow;

    @Column(name = "flow_id", updatable = false)
    private UUID flowId;

    @Column(name = "citizen_id", updatable = false)
    private UUID citizenId;

    @Column(name = "provider_id", updatable = false)
    private UUID providerId;

    @Column(name = "finger_position")
    private Integer fingerPosition;

    @Column(name = "demo", nullable = false)
    private boolean demo;

    @Column(name = "image_format", length = 8)
    private String imageFormat;

    @Column(name = "image_width")
    private Integer imageWidth;

    @Column(name = "image_height")
    private Integer imageHeight;

    @Column(name = "image_bytes")
    private Integer imageBytes;

    @Column(name = "ppi")
    private Integer ppi;

    @Column(name = "wsq_ratio")
    private Double wsqRatio;

    @Column(name = "nfiq2")
    private Integer nfiq2;

    @Column(name = "quality_status", length = 8)
    private String qualityStatus;

    @Column(name = "quality_message", length = 512)
    private String qualityMessage;

    /** PENDING until MOI answers; see V35 for the values. */
    @Column(name = "outcome", nullable = false, length = 20)
    private String outcome;

    @Column(name = "error_code")
    private Integer errorCode;

    @Column(name = "error_message", length = 512)
    private String errorMessage;

    @Column(name = "moi_request_id")
    private UUID moiRequestId;

    @Column(name = "moi_duration_ms")
    private Long moiDurationMs;
}
