-- Auth domain core tables (ADR 0007). H2/PG compatible.
-- Naming caliber: <domain>_id 36-char UUID PK, <domain>_code 16-char business code,
-- snake_case columns, audit columns, version, deleted_flag. No single-word column names.

CREATE TABLE st_auth_credential (
    auth_credential_id   VARCHAR(36)  NOT NULL PRIMARY KEY,
    tenant_id            VARCHAR(36)  NOT NULL,
    user_id              VARCHAR(36)  NOT NULL,
    auth_credential_code VARCHAR(16)  NOT NULL,
    credential_username  VARCHAR(64)  NOT NULL,
    password_hash        VARCHAR(255) NOT NULL,
    credential_status    VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    version              BIGINT       NOT NULL DEFAULT 0,
    created_by           VARCHAR(36),
    created_at           TIMESTAMP,
    updated_by           VARCHAR(36),
    updated_at           TIMESTAMP,
    deleted_by           VARCHAR(36),
    deleted_at           TIMESTAMP,
    deleted_flag         BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_auth_credential_code ON st_auth_credential (tenant_id, auth_credential_code);
CREATE UNIQUE INDEX uk_st_auth_credential_username ON st_auth_credential (tenant_id, credential_username);
CREATE UNIQUE INDEX uk_st_auth_credential_user ON st_auth_credential (tenant_id, user_id);

CREATE TABLE st_refresh_token (
    refresh_token_id       VARCHAR(36)  NOT NULL PRIMARY KEY,
    tenant_id              VARCHAR(36)  NOT NULL,
    user_id                VARCHAR(36)  NOT NULL,
    auth_credential_id     VARCHAR(36)  NOT NULL,
    refresh_token_code     VARCHAR(16)  NOT NULL,
    token_hash             VARCHAR(64)  NOT NULL,
    token_family_id        VARCHAR(36)  NOT NULL,
    signing_key_kid        VARCHAR(32)  NOT NULL,
    issued_at              TIMESTAMP    NOT NULL,
    expires_at             TIMESTAMP    NOT NULL,
    revoked_at             TIMESTAMP,
    replaced_by_token_id   VARCHAR(36),
    version                BIGINT       NOT NULL DEFAULT 0,
    created_by             VARCHAR(36),
    created_at             TIMESTAMP,
    updated_by             VARCHAR(36),
    updated_at             TIMESTAMP,
    deleted_by             VARCHAR(36),
    deleted_at             TIMESTAMP,
    deleted_flag           BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_refresh_token_code ON st_refresh_token (tenant_id, refresh_token_code);
CREATE UNIQUE INDEX uk_st_refresh_token_hash ON st_refresh_token (tenant_id, token_hash);
CREATE INDEX ix_st_refresh_token_family ON st_refresh_token (tenant_id, token_family_id);

CREATE TABLE st_auth_key (
    auth_key_id       VARCHAR(36)  NOT NULL PRIMARY KEY,
    auth_key_code     VARCHAR(16)  NOT NULL,
    signing_key_kid   VARCHAR(32)  NOT NULL,
    signing_algorithm VARCHAR(16)  NOT NULL DEFAULT 'HS256',
    key_status        VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    activated_at      TIMESTAMP,
    retired_at        TIMESTAMP,
    version           BIGINT       NOT NULL DEFAULT 0,
    created_by        VARCHAR(36),
    created_at        TIMESTAMP,
    updated_by        VARCHAR(36),
    updated_at        TIMESTAMP,
    deleted_by        VARCHAR(36),
    deleted_at        TIMESTAMP,
    deleted_flag      BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_st_auth_key_code ON st_auth_key (auth_key_code);
CREATE UNIQUE INDEX uk_st_auth_key_kid ON st_auth_key (signing_key_kid);
