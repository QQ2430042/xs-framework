# GWT spec — Manage tenant-scoped configuration items

- Domain: config (control plane)
- ADR: 0008
- Contract: `docs/spec/openapi/config-api.yaml`

## G1 — Create a config item

**Given** a tenant context is established via `X-Tenant-Id`
**When** `POST /api/v1/config-items` is called with a `configKey`
**Then** a `st_config_item` row is created with a generated `CF`-prefixed `config_item_code`,
`config_status` is `ACTIVE`, `config_type` defaults to `STRING`, and `code` is `0`.

## G2 — Upsert is idempotent per key

**Given** a config item exists for the current tenant with key `k`
**When** `POST /api/v1/config-items` is called again with the same key `k` and a new value
**Then** the existing row is updated (no duplicate), and resolving `k` returns the new value.

## G3 — Resolve by key

**Given** active config items exist in the current tenant
**When** `GET /api/v1/config-items/resolve?configKey=k` is called with the tenant header
**Then** the active item is returned; if absent or disabled, `data` is `null`.

## G4 — Disable removes it from resolution

**Given** an active config item
**When** `PATCH /api/v1/config-items/{id}/disable` is called
**Then** `config_status` becomes `DISABLED`, `list()` no longer includes it, and `resolve` returns `null`.

## G5 — Tenant isolation

**Given** no `X-Tenant-Id` header
**When** any config endpoint is called
**Then** `TENANT_REQUIRED` is returned (HTTP 400). Config scope is tenant-only; there is no global fallback.
