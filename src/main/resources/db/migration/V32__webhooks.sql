-- =============================================================================
-- V32 — Webhooks to service providers
--
-- Spec: docs/YEMEN_ID_DEVELOPER_SPEC.md §3.11, §5.4.
--
-- An event is written as one delivery row per subscribed endpoint, in the
-- same database transaction as the change it reports (outbox). A scheduled
-- dispatcher sends due rows, signed with the endpoint's secret, and retries
-- after 1 m, 5 m, 15 m, 1 h and 6 h before giving up (DEAD).
-- Payloads carry ids and statuses only — never identity data.
-- =============================================================================

create table webhook_endpoints (
    id          varchar(36)   not null,
    tenant_id   varchar(36)   not null,                        -- the service provider
    url         varchar(512)  not null,
    secret_enc  varchar(512)  not null,                        -- HMAC signing secret (column-encrypted)
    events      json,                                          -- event types to send; null = all
    active      boolean       not null default true,
    created_by  varchar(255),
    created_at  datetime(6)   not null,
    updated_at  datetime(6)   not null,
    primary key (id),
    key idx_webhook_endpoint_tenant (tenant_id, active),
    constraint fk_webhook_endpoint_tenant foreign key (tenant_id) references tenants (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table webhook_deliveries (
    id             varchar(36)   not null,
    endpoint_id    varchar(36)   not null,
    tenant_id      varchar(36)   not null,
    event_id       varchar(36)   not null,                     -- same for every endpoint; receivers dedupe on it
    event_type     varchar(40)   not null,
    payload        mediumtext    not null,
    status         varchar(16)   not null,                     -- PENDING | DELIVERED | DEAD
    attempts       int           not null default 0,
    next_retry_at  datetime(6),
    response_code  int,
    last_error     varchar(512),
    created_at     datetime(6)   not null,
    updated_at     datetime(6)   not null,
    delivered_at   datetime(6),
    primary key (id),
    unique key uk_webhook_delivery_event (endpoint_id, event_id),
    key idx_webhook_delivery_due (status, next_retry_at),
    key idx_webhook_delivery_endpoint (endpoint_id, created_at),
    constraint fk_webhook_delivery_endpoint foreign key (endpoint_id) references webhook_endpoints (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
