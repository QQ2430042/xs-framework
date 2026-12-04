-- Customer domain core table (ADR 0019). H2/PG compatible.
-- Second business domain: tenant-private customer master data.
-- Naming caliber: customer_id 36-char UUID PK, customer_code 16-char business code,
-- snake_case columns, audit columns, version, deleted_flag. No single-word column names.

CREATE TABLE st_customer (
    customer_id      VARCHAR(36)   NOT NULL PRIMARY KEY,
    tenant_id        VARCHAR(36)   NOT NULL,
    customer_code    VARCHAR(16)   NOT NULL,
    customer_name    VARCHAR(128)  NOT NULL,
    customer_level   VARCHAR(16)   NOT NULL DEFAULT 'NORMAL',
    customer_status  VARCHAR(16)   NOT NULL DEFAULT 'ACTIVE',
    customer_phone   VARCHAR(32),
    customer_email   VARCHAR(128),
    customer_remark  VARCHAR(255),
    version          BIGINT        NOT NULL DEFAULT 0,
    created_by       VARCHAR(36),
    created_at       TIMESTAMP,
    updated_by       VARCHAR(36),
    updated_at       TIMESTAMP,
    deleted_by       VARCHAR(36),
    deleted_at       TIMESTAMP,
    deleted_flag     BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_customer_code ON st_customer (tenant_id, customer_code);
CREATE INDEX ix_st_customer_status ON st_customer (tenant_id, customer_status);
