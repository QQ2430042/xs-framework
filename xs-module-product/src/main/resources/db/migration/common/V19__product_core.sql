-- Product domain core table (ADR 0020). H2/PG compatible.
-- Third business domain: tenant-private product master data.
-- Naming caliber: product_id 36-char UUID PK, product_code 16-char business code,
-- snake_case columns, audit columns, version, deleted_flag. No single-word column names.

CREATE TABLE st_product (
    product_id       VARCHAR(36)   NOT NULL PRIMARY KEY,
    tenant_id        VARCHAR(36)   NOT NULL,
    product_code     VARCHAR(16)   NOT NULL,
    product_name     VARCHAR(128)  NOT NULL,
    product_category VARCHAR(32),
    product_price    DECIMAL(19,2) NOT NULL,
    product_stock    INTEGER       NOT NULL DEFAULT 0,
    product_status   VARCHAR(16)   NOT NULL DEFAULT 'DRAFT',
    product_remark   VARCHAR(255),
    version          BIGINT        NOT NULL DEFAULT 0,
    created_by       VARCHAR(36),
    created_at       TIMESTAMP,
    updated_by       VARCHAR(36),
    updated_at       TIMESTAMP,
    deleted_by       VARCHAR(36),
    deleted_at       TIMESTAMP,
    deleted_flag     BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_product_code ON st_product (tenant_id, product_code);
CREATE INDEX ix_st_product_status ON st_product (tenant_id, product_status);
