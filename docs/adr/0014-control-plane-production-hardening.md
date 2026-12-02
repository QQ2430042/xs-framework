# ADR 0014: Control-plane production hardening

- Status: Accepted
- Related: ADR 0009 (JWT filter), ADR 0010 (RBAC), ADR 0012 (outbox), ADR 0013 (trace id), VISION step 5, CI_GATES W04

## Context

After ADR 0013 the console UI and the two-service split existed, but every standalone assembly still ran in development header mode: only `xs-app-monolith` carried an `application-prod.yml`, the global permission dictionary was never seeded (V12 protects it behind the `xs_console` RLS role), and the hand-written 401/403 JSON bodies still reported `traceId: null`. Production therefore had no usable JWT + RBAC path outside the monolith.

## Decision

1. **A production profile for the control-plane assembly.** `xs-app-console` gets `application-prod.yml` with `xs.tenant.allow-header=false` and `xs.authz.seed-permissions=true`. `rls-enabled` is deliberately left to `application-pg.yml`, which must be activated together with `prod` on real PostgreSQL: enabling it in `prod` would wrap an H2 datasource in `TenantRlsDataSource` and fail on `select set_config(...)` during a prod-profile smoke run. `xs-app-monolith`'s prod profile is corrected to the same split of responsibilities.

2. **Static assets are public, APIs are not.** `JwtTenantFilter`'s bootstrap whitelist gains `/`, `/index.html` and `/favicon.ico` only. **No `/api/v1/*` path was added** — the ADR 0010 decision to keep `/api/v1/authz` out of header-trusted paths stands. The UI now accepts a Bearer Token and sends it on every API call, so the same page works in both dev and JWT mode.

3. **All JSON responses carry the trace id.** `JwtTenantFilter` (401) and `AuthorizationInterceptor` (403) embed `TraceContext.current()` in their manual JSON, closing the last gap left by ADR 0013. Bootstrap 401 responses now agree with the `X-Trace-Id` response header.

4. **Idempotent permission seeding.** `PermissionPointSeeder` is an `ApplicationRunner` gated by `xs.authz.seed-permissions`. It inserts the seven `@RequirePermission` keys with `INSERT ... SELECT ... WHERE NOT EXISTS`. On PostgreSQL it executes `SET LOCAL ROLE xs_console` inside one transaction because V12 grants write access on `st_permission_point` only to that role; on H2 there is no RLS. A missing role grant is a warning, never a startup failure. Only the global dictionary is seeded — roles and bindings stay tenant-private and are managed through `/api/v1/authz` with a verified JWT.

5. **Keep contracts untouched.** No controller, path or schema change: G05/G06/G07 stay at `8 specs / 28 paths / 36 operations` with zero runtime drift. The seeder uses raw JDBC precisely so no new entity/migration is needed.

## Consequences

- The console service now supports a complete production chain: bootstrap credential (header-trusted) → login → JWT → deny-by-default 403 → seeded permission points → role/binding via JWT-protected authz endpoints → 200, with a trace id on every response.
- Three new integration cases (`ConsoleProductionIntegrationTest`) plus a tightened UI test; the suite grows from 53 to **56 tests**.
- Production smoke is run against a real boot jar. On PostgreSQL the seeder requires `GRANT xs_console TO <app login>`, already called out in W04; without it seeding is skipped with a warning and the operator can seed through the authz service layer.
- `xs-app-order` still runs in header mode: it deliberately does not assemble `xs-module-auth` / `xs-module-authz`. Giving it JWT verification requires a dependency and assembly change and is a separate step, not a hidden gap in this ADR.
- The UI has **no login page**; it is an ops console that consumes a token supplied by the operator. A real sign-in flow remains out of scope.
