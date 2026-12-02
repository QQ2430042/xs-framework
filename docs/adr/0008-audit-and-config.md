# ADR 0008 — Audit and config control-plane domains

- Status: Accepted
- Date: 2026-12-01
- Deciders: project owner
- Related: ADR 0005 (console/business modules), ADR 0006 (five calibers), ADR 0007 (auth)

## Context

The console control plane still lacks audit (operation trace) and config (runtime configuration
distribution) after `tenant` and `auth` landed. The framework deliberately keeps a minimal dependency
footprint and enforces module boundaries via ArchUnit; every new domain must keep `verify.sh` green.

## Decision

1. **Two new vertical slices**: `xs-api-audit` + `xs-module-audit` and
   `xs-api-config` + `xs-module-config`, plus independent assemblies `xs-app-audit` (18084) and
   `xs-app-config` (18085). Wired into `xs-app-monolith` as well.
2. **Audit table** `st_audit_event` uses `GlobalEntity` with `tenant_id` as a plain column: the console
   queries audit events across tenants, so `@TenantId` auto-filtering would hide rows. Append-only:
   the service exposes no update/delete; Flyway V7 creates it (common), V8 adds a `xs_console` RLS
   policy on PostgreSQL.
3. **Config table** `st_config_item` uses `BaseEntity` (tenant-private, `@TenantId` + RLS). Scope is
   **tenant-only** (no global fallback): `get(key)` resolves against the current tenant. Flyway V9
   (common) / V10 (PG RLS). Unique `(tenant_id, config_key)`.
4. **Instrumentation is explicit, not AOP**: no new AOP dependency (would drift G03 and violate the
   minimal-dependency style). `user`/`tenant`/`auth` modules depend only on `xs-api-audit` and call
   `AuditPort.record(...)` through an optional `ObjectProvider<AuditPort>`, so standalone assemblies
   without the audit module still start. Audit recording is best-effort and never fails a business
   operation.
5. **Audit failure isolation**: `AuditService.record` runs with `REQUIRES_NEW` so a failed audit write
   (e.g. a tenant bootstrap operation with no tenant context) cannot mark the caller's transaction
   rollback-only. Verified by `TenantApiIntegrationTest`.
6. **Naming caliber**: every column is a compound name (`audit_event_id`, `config_item_code`,
   `action_code`, ...), 36-char UUID `<domain>_id` PK, 16-char `<domain>_code`, snake_case, audit
   columns, `version`, `deleted_flag`. No single-word column names.
7. No new third-party dependency: the dependency-baseline diff is only internal module coordinates
   and the `xs-api-audit` edges added to three modules.

## Consequences

- Flyway versions V7–V10 are now allocated to audit/config; future domains continue at V11.
- The dependency baseline (G03) is updated in this ADR's commit to reflect the six new internal
  coordinates and three new inter-module edges.
- Audit events emitted by `user`/`tenant`/`auth` are best-effort: if the audit domain is absent or a
  write fails, the business operation still succeeds. This is acceptable for an operation log; a
  compliance-grade guaranteed audit trail would need an outbox (ADR 0003), deferred.
