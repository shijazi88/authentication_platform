-- =============================================================================
-- V30 — Yemen ID citizen app (CID): service-provider consent and the
-- built-in authenticator binding
--
-- Spec: docs/YEMEN_ID_DEVELOPER_SPEC.md §3.4, §3.5, §4.2, §4.3, §5, §9.
--
-- "Service provider" = any tenant (banks, telecom operators, insurers,
-- government services …), not only banks.
-- =============================================================================

-- Catalog: the CID service and its billable operations. Prices are 0 until
-- the business sets them in the admin catalog or per plan.
insert into service_definitions (id, code, name, description, connector_key, active, created_at) values
    ('11111111-1111-1111-1111-111111111112', 'CITIZEN_ID', 'Yemen ID Citizen App',
     'Citizen consent, authenticator codes and confirmations through the Yemen ID app', 'CITIZEN_ID', true, now(6));

insert into service_operations (id, service_id, code, name, description,
                                default_unit_price, currency, active, created_at) values
    ('22222222-2222-2222-2222-222222222301', '11111111-1111-1111-1111-111111111112',
     'consent_open', 'Customer consent bundle', 'Billed when the citizen approves (includes the MOI fingerprint match)',
     0, 'YER', true, now(6)),
    ('22222222-2222-2222-2222-222222222302', '11111111-1111-1111-1111-111111111112',
     'auth_otp', 'OTP confirmation', 'Billed when a code is accepted', 0, 'YER', true, now(6)),
    ('22222222-2222-2222-2222-222222222303', '11111111-1111-1111-1111-111111111112',
     'auth_push', 'Push approval', 'Billed when the citizen answers the push', 0, 'YER', true, now(6)),
    ('22222222-2222-2222-2222-222222222304', '11111111-1111-1111-1111-111111111112',
     'auth_bio', 'Biometric confirmation', 'Billed when MOI returns a verdict', 0, 'YER', true, now(6)),
    ('22222222-2222-2222-2222-222222222305', '11111111-1111-1111-1111-111111111112',
     'doc_verify', 'Document verification', 'Billed when a check returns a result', 0, 'YER', true, now(6)),
    ('22222222-2222-2222-2222-222222222306', '11111111-1111-1111-1111-111111111112',
     'device_rebind', 'Device re-binding', 'Billed when a re-binding succeeds', 0, 'YER', true, now(6));

-- A service provider asks a citizen to approve sharing their identity.
create table cid_consents (
    id                  varchar(36)    not null,
    tenant_id           varchar(36)    not null,                 -- the service provider
    credential_id       varchar(36)    not null,                 -- API key that created it
    citizen_id          varchar(36)    not null,
    purpose             varchar(30)    not null,                 -- ACCOUNT_OPENING | SERVICE_REGISTRATION | KYC_UPDATE
    provider_reference  varchar(64),                             -- the provider's own reference, echoed back
    requested_fields    json,
    display_hash        char(64)       not null,                 -- SHA-256 of what the citizen is shown; signed by the device
    status              varchar(20)    not null,                 -- PENDING | APPROVED | REJECTED | EXPIRED | CANCELLED
    reject_reason       varchar(30),                             -- CITIZEN_DECLINED | BIOMETRIC_FAILED
    transaction_id      varchar(36)    not null,                 -- billing transaction (wallet held at creation, refunded unless approved)
    unit_price_minor    bigint         not null,
    currency            varchar(3)     not null,
    biometric_attempts  int            not null default 0,
    approval_signature  text,                                    -- device JWS over the decision
    approval_device_id  varchar(36),
    approval_method     varchar(20),                             -- FINGERPRINT (v1)
    fields_released     json,
    identity_enc        mediumblob,                              -- projected MOI data, held encrypted for a short window then purged
    identity_purged_at  datetime(6),
    expires_at          datetime(6)    not null,
    decided_at          datetime(6),
    created_at          datetime(6)    not null,
    updated_at          datetime(6)    not null,
    primary key (id),
    key idx_cid_consent_citizen (citizen_id, status),
    key idx_cid_consent_tenant (tenant_id, created_at),
    key idx_cid_consent_expiry (status, expires_at),
    constraint fk_cid_consent_tenant foreign key (tenant_id) references tenants (id),
    constraint fk_cid_consent_citizen foreign key (citizen_id) references cid_citizens (id),
    constraint fk_cid_consent_tx foreign key (transaction_id) references transactions (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

-- Built-in authenticator: one binding per (service provider, citizen). The QR
-- carries a one-time token; the TOTP secret goes straight to the device.
create table cid_otp_bindings (
    id                  varchar(36)    not null,
    tenant_id           varchar(36)    not null,
    citizen_id          varchar(36)    not null,
    consent_id          varchar(36)    not null,
    device_id           varchar(36),                             -- device that claimed the token and holds the secret
    secret_enc          varbinary(512),
    binding_token_hash  char(64)       not null,
    binding_token_enc   varbinary(512),                          -- kept only until claimed or expired, so a polling provider can show the QR again
    token_expires_at    datetime(6)    not null,
    token_claimed_at    datetime(6),
    status              varchar(20)    not null,                 -- ISSUED | CLAIMED | ACTIVE | LOCKED | REVOKED
    last_used_step      bigint,
    failed_attempts     int            not null default 0,
    locked_until        datetime(6),
    created_at          datetime(6)    not null,
    updated_at          datetime(6)    not null,
    primary key (id),
    unique key uk_cid_binding_token (binding_token_hash),
    key idx_cid_binding_pair (tenant_id, citizen_id, status),
    constraint fk_cid_binding_tenant foreign key (tenant_id) references tenants (id),
    constraint fk_cid_binding_citizen foreign key (citizen_id) references cid_citizens (id),
    constraint fk_cid_binding_consent foreign key (consent_id) references cid_consents (id),
    constraint fk_cid_binding_device foreign key (device_id) references cid_devices (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
