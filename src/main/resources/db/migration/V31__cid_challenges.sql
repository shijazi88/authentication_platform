-- =============================================================================
-- V31 — Yemen ID citizen app (CID): transaction confirmation (challenges)
--
-- Spec: docs/YEMEN_ID_DEVELOPER_SPEC.md §3.6, §4.4, §5.3, §8, §9.
--
-- A service provider asks the citizen to confirm an action. The risk policy
-- turns it into ordered steps (OTP, PUSH, BIOMETRIC). Each step's price is
-- held when the challenge is created and kept only when that step is earned:
-- an accepted code, an answered push, a MOI verdict. The rest is refunded.
-- =============================================================================

create table cid_challenges (
    id                  varchar(36)  not null,
    tenant_id           varchar(36)  not null,                   -- the service provider
    credential_id       varchar(36)  not null,
    citizen_id          varchar(36)  not null,
    action_type         varchar(30)  not null,                   -- LOGIN | PAYMENT | PAYMENT_NEW_RECIPIENT | CREDENTIAL_CHANGE | LIMIT_CHANGE | PROFILE_CHANGE | OTHER
    requested_method    varchar(10),                             -- what the provider asked for; the policy may add steps
    policy_raised       boolean      not null default false,
    display_payload     json         not null,                   -- what the citizen is shown (amount, recipient — masked by the provider)
    display_hash        char(64)     not null,                   -- SHA-256 of what is shown; signed by the device
    provider_reference  varchar(64),
    status              varchar(20)  not null,                   -- PENDING | APPROVED | REJECTED | FAILED | EXPIRED
    current_step        int          not null default 1,
    expires_at          datetime(6)  not null,
    decided_at          datetime(6),
    created_at          datetime(6)  not null,
    updated_at          datetime(6)  not null,
    primary key (id),
    key idx_cid_challenge_citizen (citizen_id, status),
    key idx_cid_challenge_tenant (tenant_id, created_at),
    key idx_cid_challenge_expiry (status, expires_at),
    constraint fk_cid_challenge_tenant foreign key (tenant_id) references tenants (id),
    constraint fk_cid_challenge_citizen foreign key (citizen_id) references cid_citizens (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table cid_challenge_steps (
    id                varchar(36)  not null,
    challenge_id      varchar(36)  not null,
    step_order        int          not null,
    method            varchar(10)  not null,                     -- OTP | PUSH | BIOMETRIC
    status            varchar(20)  not null,                     -- WAITING | PENDING | APPROVED | REJECTED | FAILED | EXPIRED | SKIPPED
    attempts          int          not null default 0,           -- fingerprint attempts (BIOMETRIC)
    signature         text,                                      -- device JWS over the decision (PUSH, BIOMETRIC)
    transaction_id    varchar(36)  not null,                     -- held price; MOI call log key for BIOMETRIC
    unit_price_minor  bigint       not null,
    currency          varchar(3)   not null,
    decided_at        datetime(6),
    created_at        datetime(6)  not null,
    updated_at        datetime(6)  not null,
    primary key (id),
    unique key uk_cid_step_order (challenge_id, step_order),
    constraint fk_cid_step_challenge foreign key (challenge_id) references cid_challenges (id),
    constraint fk_cid_step_tx foreign key (transaction_id) references transactions (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
