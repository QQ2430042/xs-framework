# ADR 0007: auth domain and JWT lifecycle

Status: accepted

## Context

`VISION.md` marks the `auth` / `authorization` console domain as "Not started". The framework can already resolve the tenant from the development `X-Tenant-Id` header, but the production profile disables header trust and expects a signed JWT claim issued by an internal `auth` domain. Until that domain exists the production profile is unusable. This ADR fixes the boundary-changing decisions for the first slice of `auth`: authentication, refresh tokens, logout revocation and signing-key rotation. Authorization (permission points, deny by default) is intentionally out of scope for this slice.

## Decision

| # | Decision point | Choice | Rationale |
|---|---|---|---|
| 1 | Credential source | `auth` owns `st_auth_credential`; `user` is not modified | Keeps the credential lifecycle inside the identity domain; no cross-module entity import (ArchUnit slice rule). |
| 2 | Password storage | PBKDF2WithHmacSHA256 (JDK built-in), salted, no plaintext | Zero new framework dependency; avoids pulling Spring Security into the base. |
| 3 | Refresh-token entity | `BaseEntity` (`@TenantId` + PG RLS) | Stronger isolation; tenant is the first dimension of login. All three token endpoints require `X-Tenant-Id`. |
| 4 | Signing keys | Metadata in `st_auth_key`; key material injected from env `XS_AUTH_KEYS` | Keys never land in the database; rotation is a config change; satisfies W02 secret scan. |
| 5 | JWT implementation | JDK `javax.crypto` HmacSHA256 (zero new dependency) | Keeps the dependency tree unchanged (G03 baseline stays green), no Spring Security stack, consistent with the framework's minimal-dependency style. HS256 is simple and fully controllable with `Mac` + `Base64.getUrlEncoder()`. |
| 6 | Refresh-token rotation | Rotate on refresh; replay of a revoked token revokes the whole family | Standard refresh-token replay detection. |
| 7 | Deployment | New `xs-app-auth` assembly (port 18083) plus `xs-module-auth` wired into the monolith | Proves the vertical-slice template can be assembled independently, as `VISION.md` requires. |

## Data model (Flyway common V5, PG V6)

Naming follows the framework caliber: every table has a `<domain>_id` 36-char UUID primary key, a `<domain>_code` 16-char business code, snake_case columns, audit columns, `version` and `deleted_flag`. **No single-word column names** — every non-structural column carries a domain-qualified prefix.

- `st_auth_credential` (tenant-private, `BaseEntity`): `auth_credential_id`(36) PK, `tenant_id`(36), `user_id`(36), `auth_credential_code`(16), `credential_username`(64), `password_hash`(255), `credential_status`(16), audit columns, `version`, `deleted_flag`. Unique `(tenant_id, credential_username)` and `(tenant_id, user_id)` partial indexes.
- `st_refresh_token` (tenant-private, `BaseEntity`): `refresh_token_id`(36) PK, `tenant_id`(36), `user_id`(36), `auth_credential_id`(36), `refresh_token_code`(16), `token_hash`(64, SHA-256 of the opaque token), `token_family_id`(36), `signing_key_kid`(32), `issued_at`, `expires_at`, `revoked_at`, `replaced_by_token_id`(36), audit columns, `version`, `deleted_flag`. Unique `(tenant_id, token_hash)`; index `(tenant_id, token_family_id)`.
- `st_auth_key` (control-plane, `GlobalEntity`): `auth_key_id`(36) PK, `auth_key_code`(16), `signing_key_kid`(32) UNIQUE, `signing_algorithm`(16), `key_status`(16: ACTIVE/ROTATED/REVOKED), `activated_at`, `retired_at`, audit columns, `version`, `deleted_flag`. No key material column. The JWT header still uses the protocol-standard `kid`; only the database column is `signing_key_kid`.

PG V6 enables RLS on the two tenant-private tables with `app.tenant_id` policies and grants `xs_console` read on `st_auth_key`.

## Token contract

- Access token: JWT, header `kid`, claims `sub`(userId), `tid`(tenantId), `jti`, `iat`, `exp` (15 min). Verified by looking up `kid` in `st_auth_key` and resolving the secret from `XS_AUTH_KEYS`.
- Refresh token: opaque random 128-bit value, Base64URL encoded; only its SHA-256 hash is stored. 7-day lifetime.
- `XS_AUTH_KEYS` format: `kid1=base64urlSecret1,kid2=base64urlSecret2`. The ACTIVE row in `st_auth_key` signs new tokens; any ACTIVE/ROTATED key can verify until its tokens expire.

## API surface

- `POST /api/v1/auth/login` → `LoginView{username,password}` → `TokenView`
- `POST /api/v1/auth/refresh` → `RefreshView{refreshToken}` → `TokenView`
- `POST /api/v1/auth/logout` → `RevokeView{refreshToken}` → empty
- `POST /api/v1/auth/credentials` → `CreateCredentialView{userId,username,password}` → `CredentialView` (bootstrap/admin; tenant header required)

All endpoints require `X-Tenant-Id`. `TokenView{accessToken,refreshToken,tokenType,expiresIn,kid}`.

## Consequences

- The production profile becomes usable for login once `XS_AUTH_KEYS` is supplied; tenant context is then set from the verified JWT `tid` claim instead of the header.
- Because refresh tokens are `BaseEntity`, a client calling `/refresh` or `/logout` must send `X-Tenant-Id` even though its access token may be expired. This is accepted and documented in the spec.
- `st_auth_credential` duplicates the concept of a user but not its data: it references `user_id` without importing `xs-module-user`, so ArchUnit slice isolation holds.
- A replayed (already revoked) refresh token revokes all tokens in its family; callers must obtain a fresh credential afterward.
- G05/G06/G07 gates must be extended with `docs/spec/openapi/auth-api.yaml` and the regenerated runtime contract before the build stays green.
