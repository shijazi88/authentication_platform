-- =============================================================================
-- V34 — Yemen ID push notifications (outbox)
--
-- Spec: docs/YEMEN_ID_DEVELOPER_SPEC.md §6.3.
--
-- A push is written in the same database transaction as the request it
-- announces, then sent right after commit (FCM or APNs) and retried by a
-- sweeper on temporary errors. Rows carry no PII: a type, the id the app
-- fetches over the signed API, and the delivery outcome for support.
-- The push token itself stays encrypted on cid_devices.
-- =============================================================================

create table cid_push_messages (
    id                   varchar(36)   not null,              -- also sent to the app as messageId (dedupe)
    citizen_id           varchar(36)   not null,
    device_id            varchar(36)   not null,
    type                 varchar(30)   not null,              -- CONSENT | CHALLENGE | DEVICE_CHANGE_STARTED | DEVICE_REPLACED
    ref_id               varchar(36)   not null,              -- what the app fetches (consent, challenge, enrollment or device id)
    provider             varchar(10),                         -- FCM | APNS | HMS, set when sending
    status               varchar(12)   not null,              -- PENDING | SENDING | SENT | FAILED | SKIPPED | EXPIRED
    attempts             int           not null default 0,
    next_attempt_at      datetime(6),
    expires_at           datetime(6)   not null,              -- not sent after this
    provider_message_id  varchar(200),
    last_error           varchar(500),
    created_at           datetime(6)   not null,
    updated_at           datetime(6)   not null,
    sent_at              datetime(6),
    primary key (id),
    key idx_cid_push_due (status, next_attempt_at),
    key idx_cid_push_citizen (citizen_id, created_at),
    key idx_cid_push_device (device_id, created_at),
    key idx_cid_push_created (created_at)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
