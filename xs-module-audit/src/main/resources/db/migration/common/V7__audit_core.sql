-- Audit domain core table (ADR 0008). H2/PG compatible.
-- Control-plane append-only log: GlobalEntity, tenant_id is a plain column for cross-tenant console queries.
-- Naming caliber: <domain>_id 36-char UUID PK, <domain>_code 16-char business code,
-- snake_case columns, audit columns, version, deleted_flag. No single-word column names.

CREATE TABLE st_audit_event (
    audit_event_id   VARCHAR(36)  NOT NULL PRIMARY KEY,
    audit_event_code VARCHAR(16)  NOT NULL,
    tenant_id        VARCHAR(36)  NOT NULL,
    actor_id         VARCHAR(36),
    actor_code       VARCHAR(16),
    actor_type       VARCHAR(16)  NOT NULL DEFAULT 'SYSTEM',
    action_code      VARCHAR(64)  NOT NULL,
    target_type      VARCHAR(64),
    target_id        VARCHAR(36),
    outcome_code     VARCHAR(16)  NOT NULL DEFAULT 'SUCCESS',
    detail_json      VARCHAR(8192),
    source_ip        VARCHAR(64),
    occurred_at      TIMESTAMP    NOT NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    created_by       VARCHAR(36),
    created_at       TIMESTAMP,
    updated_by       VARCHAR(36),
    updated_at       TIMESTAMP,
    deleted_by       VARCHAR(36),
    deleted_at       TIMESTAMP,
    deleted_flag     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_audit_event_code ON st_audit_event (audit_event_code);
CREATE INDEX ix_st_audit_event_tenant_time ON st_audit_event (tenant_id, occurred_at);
CREATE INDEX ix_st_audit_event_action_time ON st_audit_event (action_code, occurred_at);
