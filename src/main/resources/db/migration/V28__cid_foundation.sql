-- =============================================================================
-- V28 — Yemen ID citizen app (CID): foundation tables
--
-- Spec: docs/YEMEN_ID_DEVELOPER_SPEC.md §3.1–§3.3, §3.8.
--
-- *_enc columns hold envelope-encrypted values (citizenid.crypto): a per-value
-- data key wrapped by the master key, then the AES-256-GCM ciphertext. The
-- national number is found by national_number_hash, an HMAC-SHA256 with a
-- server pepper — never by decrypting rows.
--
-- No identity data (name, date of birth, address) and no biometric images or
-- templates are stored for CID: identity comes from a fresh MOI match at
-- consent time.
-- =============================================================================

create table cid_citizens (
    id                      varchar(36)    not null,
    national_number_hash    char(64)       not null,
    national_number_enc     varbinary(512) not null,
    status                  varchar(20)    not null default 'PENDING',  -- PENDING | ACTIVE | SUSPENDED | REVOKED
    enrollment_level        varchar(20)    not null default 'DOC_FINGER', -- DOC_FINGER (v1) | DOC_FACE_FINGER (Phase 4)
    moi_verification_tx_id  varchar(36),                                -- transactions.id of the enrollment MOI match
    doc_check_result        varchar(20),                                -- PASS | FAIL | REVIEW
    enrolled_at             datetime(6),                                -- set when the citizen becomes ACTIVE
    created_at              datetime(6)    not null,
    updated_at              datetime(6)    not null,
    primary key (id),
    unique key uk_cid_citizen_number (national_number_hash),
    key idx_cid_citizen_status (status),
    constraint fk_cid_citizen_moi_tx foreign key (moi_verification_tx_id) references transactions (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table cid_devices (
    id                 varchar(36)     not null,
    citizen_id         varchar(36)     not null,
    public_key_jwk     text            not null,                       -- EC P-256 public key (JWK)
    key_attestation    mediumtext,                                     -- Android Key Attestation chain / iOS App Attest object
    platform           varchar(10)     not null,                       -- ANDROID | IOS
    push_provider      varchar(10),                                    -- FCM | APNS | HMS
    push_token_enc     varbinary(2048),
    status             varchar(20)     not null default 'ACTIVE',      -- ACTIVE | REPLACED | REVOKED
    bound_at           datetime(6)     not null,
    last_seen_at       datetime(6),
    -- One ACTIVE device per citizen: MySQL has no partial unique index, so a
    -- generated column holds citizen_id only while ACTIVE (NULLs never clash).
    active_citizen_id  varchar(36) generated always as (case when status = 'ACTIVE' then citizen_id end) stored,
    primary key (id),
    unique key uk_cid_device_active (active_citizen_id),
    key idx_cid_device_citizen (citizen_id, status),
    -- No ON DELETE CASCADE: MySQL forbids it on a base column of a stored
    -- generated column. Citizens are revoked, never hard-deleted.
    constraint fk_cid_device_citizen foreign key (citizen_id) references cid_citizens (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table cid_documents (
    id                         varchar(36)     not null,
    citizen_id                 varchar(36)     not null,
    doc_type                   varchar(20)     not null default 'NATIONAL_ID',
    ocr_national_number_hash   char(64),                               -- same HMAC as cid_citizens.national_number_hash
    ocr_name_enc               varbinary(1024),
    ocr_dob_enc                varbinary(512),
    expiry_date                date,
    mrz_valid                  boolean,
    tamper_score               int,
    result                     varchar(20)     not null,               -- PASS | FAIL | REVIEW
    created_at                 datetime(6)     not null,
    primary key (id),
    key idx_cid_document_citizen (citizen_id, created_at),
    constraint fk_cid_document_citizen foreign key (citizen_id) references cid_citizens (id) on delete cascade
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

-- Replay protection for device-signed app requests (spec §6): a nonce is
-- accepted once; rows are purged after they expire.
create table cid_app_nonces (
    nonce       varchar(64)  not null,
    device_id   varchar(36)  not null,
    expires_at  datetime(6)  not null,
    primary key (nonce),
    key idx_cid_nonce_expiry (expires_at),
    constraint fk_cid_nonce_device foreign key (device_id) references cid_devices (id) on delete cascade
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
