-- =============================================================================
-- V35 — Yemen ID fingerprint checks (support trail)
--
-- One row per fingerprint the app sends: enrollment, device change, consent or
-- confirmation. It records what the quality check measured and what MOI
-- answered, so support can follow an enrollment or a request end to end. The
-- image itself is never stored; the MOI request/response are in moi_api_calls
-- (moi_request_id = moi_api_calls.transaction_id).
-- =============================================================================

create table cid_fingerprint_checks (
    id                 varchar(36)   not null,
    created_at         datetime(6)   not null,
    updated_at         datetime(6)   not null,
    flow               varchar(20)   not null,              -- ENROLLMENT | DEVICE_CHANGE | CONSENT | CHALLENGE
    flow_id            varchar(36),                         -- enrollment / consent / challenge id
    citizen_id         varchar(36),
    provider_id        varchar(36),                         -- tenant of the consent or challenge; null for enrollment
    finger_position    int,
    demo               boolean       not null default false,
    image_format       varchar(8),
    image_width        int,
    image_height       int,
    image_bytes        int,
    ppi                int,
    wsq_ratio          double,
    nfiq2              int,
    quality_status     varchar(8),                          -- PASS | WARN | FAIL | SKIP
    quality_message    varchar(512),
    outcome            varchar(20)   not null,              -- PENDING | MATCH | NO_MATCH | NOT_FOUND | MOI_ERROR | QUALITY_REJECTED | REAL_OFF | DEMO_MATCH | DEMO_NO_MATCH
    error_code         int,
    error_message      varchar(512),
    moi_request_id     varchar(36),
    moi_duration_ms    bigint,
    primary key (id),
    key idx_cid_fp_checks_created (created_at),
    key idx_cid_fp_checks_flow (flow_id, created_at),
    key idx_cid_fp_checks_citizen (citizen_id, created_at),
    key idx_cid_fp_checks_outcome (outcome, created_at)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
