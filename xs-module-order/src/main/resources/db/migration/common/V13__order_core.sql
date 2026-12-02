-- Order domain core tables (ADR 0011). H2/PG compatible.
-- First business domain: tenant-private order header + line items in one transaction.
-- Naming caliber: <domain>_id 36-char UUID PK, <domain>_code 16-char business code,
-- snake_case columns, audit columns, version, deleted_flag. No single-word column names.

CREATE TABLE st_order (
    order_id           VARCHAR(36)   NOT NULL PRIMARY KEY,
    tenant_id          VARCHAR(36)   NOT NULL,
    order_code         VARCHAR(16)   NOT NULL,
    order_customer_id  VARCHAR(36)   NOT NULL,
    order_total_amount NUMERIC(18,2) NOT NULL,
    order_status       VARCHAR(16)   NOT NULL DEFAULT 'CREATED',
    order_remark       VARCHAR(255),
    version            BIGINT        NOT NULL DEFAULT 0,
    created_by         VARCHAR(36),
    created_at         TIMESTAMP,
    updated_by         VARCHAR(36),
    updated_at         TIMESTAMP,
    deleted_by         VARCHAR(36),
    deleted_at         TIMESTAMP,
    deleted_flag       BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_order_code ON st_order (tenant_id, order_code);
CREATE INDEX ix_st_order_status ON st_order (tenant_id, order_status);

CREATE TABLE st_order_item (
    order_item_id     VARCHAR(36)   NOT NULL PRIMARY KEY,
    tenant_id         VARCHAR(36)   NOT NULL,
    order_item_code   VARCHAR(16)   NOT NULL,
    order_id          VARCHAR(36)   NOT NULL,
    product_name      VARCHAR(128)  NOT NULL,
    item_quantity     INTEGER       NOT NULL,
    item_unit_price   NUMERIC(18,2) NOT NULL,
    item_line_amount  NUMERIC(18,2) NOT NULL,
    version           BIGINT        NOT NULL DEFAULT 0,
    created_by        VARCHAR(36),
    created_at        TIMESTAMP,
    updated_by        VARCHAR(36),
    updated_at        TIMESTAMP,
    deleted_by        VARCHAR(36),
    deleted_at        TIMESTAMP,
    deleted_flag      BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_order_item_code ON st_order_item (tenant_id, order_item_code);
CREATE INDEX ix_st_order_item_order ON st_order_item (tenant_id, order_id);
