# ADR 0010: Authorization domain (RBAC, deny by default)

- Status: Accepted
- Related: ADR 0005 (console/business modules), ADR 0006 (caliber 2: console scope), ADR 0007 (auth/JWT), ADR 0009 (JWT verification filter)

## Context

ADR 0009 made production tenant context trustworthy by verifying the bearer JWT and
reading `tid` from it. But the framework still had no authorization: any caller with a
valid token could invoke any endpoint. The console scope in ADR 0006 includes
`authorization` as the last unbuilt control-plane domain, with a "deny by default"
caliber. This ADR defines how permissions are modeled and enforced.

## Decision

1. **Model — full RBAC (four tables).**
   - `st_permission_point` (`GlobalEntity`, Flyway V11): a global permission dictionary;
     `permission_key` (e.g. `user:create`) is unique across the control plane. Permission
     definitions are shared by all tenants; only the assignments are tenant-scoped.
   - `st_role` (`BaseEntity`, V11): tenant-private role with `role_code`/`role_name`.
   - `st_role_permission` (`BaseEntity`, V11): role ↔ permission-point binding.
   - `st_user_role` (`BaseEntity`, V11): `user_id` ↔ role binding. `user_id` is the JWT
     `sub` claim issued by the auth domain (ADR 0007).
   Three tenant-private tables carry `@TenantId` and PG RLS (V12); all fields use
   compound names and `<domain>_id`/`<domain>_code` conventions (no single-word columns).

2. **Enforcement — annotation + interceptor, zero new dependency.**
   - `@RequirePermission("user:create")` marks a controller method.
   - `AuthorizationInterceptor` (a `HandlerInterceptor` in `xs-module-authz`) resolves the
     verified principal from request attributes set by `JwtTenantFilter` (ADR 0009):
     `sub` → userId, `tid` → tenantId. It asks the authz service whether that user holds a
     role granting the permission key in that tenant; deny → HTTP 403 with
     `ApiResponse(code=FORBIDDEN)`.
   - No Spring Security dependency (avoids G03 dependency-baseline churn); consistent with
     the framework's minimal-dependency style.

3. **Deny-by-default scope — annotated endpoints only.**
   Endpoints carrying `@RequirePermission` are denied unless the principal holds the
   permission. Unannotated endpoints keep their current behaviour, so the existing 19
   operations / contract stay green. A future global-deny mode can be introduced by
   annotating every endpoint; that is deliberately deferred to avoid breaking the base.

4. **Identity handoff.** `JwtTenantFilter` stores verified claims in request attributes
   (`xs.auth.subject`, `xs.auth.tenantId`) so the interceptor never re-verifies the JWT.
   In dev header mode (no JWT), authorization is not enforced — the interceptor is active
   only when a verified principal attribute is present, matching the "prod-only identity"
   caliber of ADR 0009.

5. **Integration.** `xs-api-authz` (pure contracts) + `xs-module-authz` (entities, repos,
   service, controller, interceptor, annotation) + `xs-app-authz` (standalone service).
   Wired into monolith. Write operations emit `AuditPort` events via `ObjectProvider`,
   mirroring the auth/audit bridge (ADR 0008).

## Consequences

- A valid token is no longer sufficient: access is scoped by tenant-role-permission.
- The four-table model supports least-privilege role design and future permission
  grouping; the cost is more tables and assignment management endpoints.
- Enforcement depends on ADR 0009's request-attribute handoff; standalone services that
  do not yet verify JWTs cannot enforce authorization and remain header-mode dev only.
- Bootstrapping permissions needs a seed: an admin role + permission points must be
  created before endpoints can be accessed in prod. The authz management endpoints are
  **not** added to the JWT filter's header-trusted bootstrap whitelist — doing so would
  let any caller with a spoofed `X-Tenant-Id` grant itself permissions. They must be
  called with a valid JWT (and are best guarded by a bootstrap admin grant or an
  out-of-band seed job, deferred). Tests seed grants directly via the service layer.
