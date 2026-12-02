# GWT spec — Record and query audit events

- Domain: audit (control plane)
- ADR: 0008
- Contract: `docs/spec/openapi/audit-api.yaml`

## G1 — Append an audit event

**Given** a caller supplies a tenant, an action code and an outcome
**When** `POST /api/v1/audit-events` is called with a valid `RecordAuditRequest`
**Then** one `st_audit_event` row is appended with a generated `AE`-prefixed `audit_event_code`,
`occurred_at` is set to the server time, and the response `code` is `0` with the created `AuditEventView`.

## G2 — Query across tenants

**Given** audit events exist for multiple tenants and actions
**When** `GET /api/v1/audit-events` is called with `tenantId` and `actionCode` filters
**Then** only matching events are returned, ordered by `occurred_at` descending, and `code` is `0`.

## G3 — Get by id

**Given** an audit event was recorded
**When** `GET /api/v1/audit-events/{auditEventId}` is called with its id
**Then** the same event is returned; an unknown id yields `NOT_FOUND`.

## G4 — Business operations emit audit events (best-effort)

**Given** the audit module is assembled into the running application
**When** a user is created, or a tenant is created/status-changed, or login/logout succeeds
**Then** a matching `USER_CREATED` / `TENANT_CREATED` / `TENANT_STATUS_CHANGED` / `AUTH_LOGIN` /
`AUTH_LOGOUT` event is appended.
**And** if the audit module is absent (standalone assemblies) or the audit write fails, the business
operation still succeeds — audit recording runs in `REQUIRES_NEW` and failures are swallowed.
