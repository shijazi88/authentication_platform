-- =============================================================================
-- V29 — Yemen ID citizen app (CID): enrollment sessions and the app key
--
-- Spec: docs/YEMEN_ID_DEVELOPER_SPEC.md §3.9, §3.10, §4.1, §6.
-- =============================================================================

-- Enrollment MOI calls are platform cost, not bank transactions (the
-- transactions table needs a tenant and a credential), so the enrollment
-- match is traced by its request id in the MOI call log instead.
alter table cid_citizens drop foreign key fk_cid_citizen_moi_tx;
alter table cid_citizens change column moi_verification_tx_id moi_request_id varchar(36);

-- One row per enrollment attempt (start → document → fingerprint → device).
-- The app proves it owns the session with a token shown once at start; only
-- its SHA-256 is kept.
create table cid_enrollments (
    id                    varchar(36)  not null,
    citizen_id            varchar(36)  not null,
    token_hash            char(64)     not null,
    status                varchar(20)  not null,                 -- STARTED | DOCUMENT_OK | BIOMETRIC_OK | COMPLETED | REVIEW | FAILED
    document_id           varchar(36),
    document_attempts     int          not null default 0,
    fingerprint_attempts  int          not null default 0,       -- MOI calls made by this enrollment
    moi_request_id        varchar(36),                           -- request id of the MOI MATCH (moi_api_calls.transaction_id)
    failure_reason        varchar(40),
    client_ip             varchar(64),
    expires_at            datetime(6)  not null,
    created_at            datetime(6)  not null,
    updated_at            datetime(6)  not null,
    completed_at          datetime(6),
    primary key (id),
    key idx_cid_enrollment_citizen (citizen_id, created_at),
    constraint fk_cid_enrollment_citizen foreign key (citizen_id) references cid_citizens (id),
    constraint fk_cid_enrollment_document foreign key (document_id) references cid_documents (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

-- Platform key pair the app encrypts PII to (JWE RSA-OAEP-256 + A256GCM),
-- because Cloudflare ends TLS and would otherwise see the body.
create table cid_app_keys (
    kid              varchar(64)     not null,
    public_jwk       text            not null,
    private_key_enc  varbinary(4096) not null,                   -- PKCS#8, envelope-encrypted
    status           varchar(16)     not null,                   -- ACTIVE | RETIRED
    created_at       datetime(6)     not null,
    retired_at       datetime(6),
    primary key (kid),
    key idx_cid_app_key_status (status, created_at)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
