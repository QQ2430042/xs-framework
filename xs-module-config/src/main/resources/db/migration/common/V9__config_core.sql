-- Config domain core table (ADR 0008). H2/PG compatible.
-- Tenant-private configuration: BaseEntity with @TenantId, tenant_id column supplied by Hibernate.
-- Naming caliber: <domain>_id 36-char UUID PK, <domain>_code 16-char business code,
-- snake_case columns, audit columns, version, deleted_flag. No single-word column names.

CREATE TABLE st_config_item (
    config_item_id   VARCHAR(36)  NOT NULL PRIMARY KEY,
    tenant_id        VARCHAR(36)  NOT NULL,
    config_item_code VARCHAR(16)  NOT NULL,
    config_key       VARCHAR(128) NOT NULL,
    config_value     VARCHAR(8192),
    config_type      VARCHAR(16)  NOT NULL DEFAULT 'STRING',
    config_status    VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    version          BIGINT       NOT NULL DEFAULT 0,
    created_by       VARCHAR(36),
    created_at       TIMESTAMP,
    updated_by       VARCHAR(36),
    updated_at       TIMESTAMP,
    deleted_by       VARCHAR(36),
    deleted_at       TIMESTAMP,
    deleted_flag     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_config_item_code ON st_config_item (tenant_id, config_item_code);
CREATE UNIQUE INDEX uk_st_config_item_key ON st_config_item (tenant_id, config_key);
