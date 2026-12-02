-- Transactional outbox core table (ADR 0003 / ADR 0012). H2/PG compatible.
-- Shared table, logically partitioned per tenant: every statement in
-- OutboxJdbcRepository carries tenant_id explicitly, because native SQL is never
-- covered by Hibernate @TenantId (ADR 0003).
-- Naming caliber: <domain>_id 36-char UUID PK, <domain>_code 16-char business code,
-- snake_case columns, audit columns, version, deleted_flag. No single-word column names.

CREATE TABLE st_outbox_event (
    outbox_event_id          VARCHAR(36)   NOT NULL PRIMARY KEY,
    outbox_event_code        VARCHAR(16)   NOT NULL,
    tenant_id                VARCHAR(36)   NOT NULL,
    event_id                 VARCHAR(36)   NOT NULL,
    event_type_code          VARCHAR(64)   NOT NULL,
    aggregate_type_code      VARCHAR(64)   NOT NULL,
    aggregate_id             VARCHAR(36)   NOT NULL,
    event_payload_json       VARCHAR(8192),
    occurred_at              TIMESTAMP     NOT NULL,
    delivery_status_code     VARCHAR(16)   NOT NULL DEFAULT 'PENDING',
    delivery_attempt_count   INTEGER       NOT NULL DEFAULT 0,
    next_retry_at            TIMESTAMP,
    published_at             TIMESTAMP,
    last_error_message       VARCHAR(512),
    version                  BIGINT        NOT NULL DEFAULT 0,
    created_by               VARCHAR(36),
    created_at               TIMESTAMP,
    updated_by               VARCHAR(36),
    updated_at               TIMESTAMP,
    deleted_by               VARCHAR(36),
    deleted_at               TIMESTAMP,
    deleted_flag             BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_outbox_event_code ON st_outbox_event (tenant_id, outbox_event_code);
CREATE UNIQUE INDEX uk_st_outbox_event_event_id ON st_outbox_event (tenant_id, event_id);
CREATE INDEX ix_st_outbox_event_due ON st_outbox_event (delivery_status_code, next_retry_at);
CREATE INDEX ix_st_outbox_event_tenant ON st_outbox_event (tenant_id, delivery_status_code);
