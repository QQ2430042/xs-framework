-- Authorization domain core tables (ADR 0010). H2/PG compatible.
-- Full RBAC: global permission-point dictionary + tenant-private roles/bindings.
-- Naming caliber: <domain>_id 36-char UUID PK, <domain>_code 16-char business code,
-- snake_case columns, audit columns, version, deleted_flag. No single-word column names.

-- 1) Global permission-point dictionary (control plane, shared by all tenants).
CREATE TABLE st_permission_point (
    permission_point_id   VARCHAR(36)  NOT NULL PRIMARY KEY,
    permission_point_code VARCHAR(16)  NOT NULL,
    permission_key        VARCHAR(64)  NOT NULL,
    permission_desc       VARCHAR(255),
    permission_status     VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    version               BIGINT       NOT NULL DEFAULT 0,
    created_by            VARCHAR(36),
    created_at            TIMESTAMP,
    updated_by            VARCHAR(36),
    updated_at            TIMESTAMP,
    deleted_by            VARCHAR(36),
    deleted_at            TIMESTAMP,
    deleted_flag          BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_permission_point_code ON st_permission_point (permission_point_code);
CREATE UNIQUE INDEX uk_st_permission_point_key ON st_permission_point (permission_key);

-- 2) Tenant-private role.
CREATE TABLE st_role (
    role_id       VARCHAR(36)  NOT NULL PRIMARY KEY,
    tenant_id     VARCHAR(36)  NOT NULL,
    role_code     VARCHAR(16)  NOT NULL,
    role_name     VARCHAR(64)  NOT NULL,
    role_status   VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    version       BIGINT       NOT NULL DEFAULT 0,
    created_by    VARCHAR(36),
    created_at    TIMESTAMP,
    updated_by    VARCHAR(36),
    updated_at    TIMESTAMP,
    deleted_by    VARCHAR(36),
    deleted_at    TIMESTAMP,
    deleted_flag  BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_role_code ON st_role (tenant_id, role_code);

-- 3) Tenant-private role ↔ permission-point binding.
CREATE TABLE st_role_permission (
    role_permission_id   VARCHAR(36)  NOT NULL PRIMARY KEY,
    tenant_id            VARCHAR(36)  NOT NULL,
    role_permission_code VARCHAR(16)  NOT NULL,
    role_id              VARCHAR(36)  NOT NULL,
    permission_point_id  VARCHAR(36)  NOT NULL,
    version              BIGINT       NOT NULL DEFAULT 0,
    created_by           VARCHAR(36),
    created_at           TIMESTAMP,
    updated_by           VARCHAR(36),
    updated_at           TIMESTAMP,
    deleted_by           VARCHAR(36),
    deleted_at           TIMESTAMP,
    deleted_flag         BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_role_permission_code ON st_role_permission (tenant_id, role_permission_code);
CREATE UNIQUE INDEX uk_st_role_permission_pair ON st_role_permission (tenant_id, role_id, permission_point_id);
CREATE INDEX ix_st_role_permission_role ON st_role_permission (tenant_id, role_id);

-- 4) Tenant-private user ↔ role binding. user_id is the JWT sub claim.
CREATE TABLE st_user_role (
    user_role_id   VARCHAR(36)  NOT NULL PRIMARY KEY,
    tenant_id      VARCHAR(36)  NOT NULL,
    user_role_code VARCHAR(16)  NOT NULL,
    user_id        VARCHAR(36)  NOT NULL,
    role_id        VARCHAR(36)  NOT NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    created_by     VARCHAR(36),
    created_at     TIMESTAMP,
    updated_by     VARCHAR(36),
    updated_at     TIMESTAMP,
    deleted_by     VARCHAR(36),
    deleted_at     TIMESTAMP,
    deleted_flag   BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_user_role_code ON st_user_role (tenant_id, user_role_code);
CREATE UNIQUE INDEX uk_st_user_role_pair ON st_user_role (tenant_id, user_id, role_id);
CREATE INDEX ix_st_user_role_user ON st_user_role (tenant_id, user_id);
