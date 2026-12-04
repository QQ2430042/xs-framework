# Architecture vision

## Goal

Deliver a **tenant-aware microservice management console** and, at the same time, a **reusable base for business microservices**. Business capabilities are built as modules. The same modules are packaged either with the console into one monolith or deployed independently as microservices. Switching between the two is an assembly decision, not a rewrite.

## Two roles, one codebase

| Role | Nature | Typical modules | Deployment |
|---|---|---|---|
| Management console | Control plane | `tenant`, `user`, `auth`, `authorization`, `audit`, `config` | Bundled into the monolith, or shipped as its own console service |
| Business service | Data plane | `order`, `product`, `billing`, ... | Bundled into the monolith, or one `xs-app-<domain>` per domain |

Both roles are built from the same module template (`api-*` + `module-*` + optional `app-*`). The console is not a privileged layer above business modules; it is a set of domains that happens to manage tenants and access. Business modules never import a console module implementation — they call its `api-*` ports, exactly as they would call any other domain.

## Packaging modes

```text
Monolith (development / small deployment)
  xs-app-monolith
    + console modules:  tenant, user, auth, authorization, audit, config
    + business modules: order, product, billing, ...
    + one shared database, one schema, st_/sv_ prefixes (RLS on tenant_id)

Microservices (scale-out)
  xs-app-console   -> console modules only
  xs-app-order     -> order module + remote adapters for console ports
  xs-app-product   -> product module + remote adapters for console ports
  ...              -> one process per domain, each owning its tables
```

Rules that make both modes possible:

1. `xs-api-*` is pure Java. No Spring, Jakarta, JPA, or web dependency. It is the seam that stays intact when a call becomes remote.
2. `xs-module-*` communicates only through `api-*`. No cross-module entity, repository, or impl import.
3. A port has two adapter flavours: a local bean inside the monolith, and a remote adapter (Spring HTTP Interface Client over HTTP/JSON) inside a standalone service. The module code is identical. gRPC is deliberately not adopted (ADR 0003).
4. Each domain owns its tables and Flyway scripts. Cross-domain reads go through ports, never through joins.
5. `tenant_id` is on every business table; Hibernate `@TenantId` plus PostgreSQL RLS enforce isolation in both modes.
6. Domain events carry `tenant_id`; in-process publishing in the monolith is replaced by a **per-service local outbox** plus a pluggable delivery sink (HTTP adapter today, broker later) in microservices. The outbox row shares the business transaction, so a split does not lose events.

## Tenant context propagation

- In-process: `TenantContext` ThreadLocal, set by `TenantContextFilter` from the `X-Tenant-Id` header (development) or from a verified JWT claim (production).
- Cross-service: propagate the tenant identifier in the HTTP request header; the receiving service re-establishes `TenantContext`. gRPC is not adopted (ADR 0003).
- Cross-service (production): internal writes carry a short-lived M2M service token (`sub=svc:*`, empty permissions) issued by `ServiceTokenIssuer`; the receiving service verifies it with the same HS256 key. A user's JWT is never forwarded for machine writes (ADR 0015).
- Async: `DomainEvent` carries `tenant_id`; consumers open their context explicitly. No implicit ThreadLocal inheritance.

The production profile disables header trust (`xs.tenant.allow-header=false`) and enables RLS (`xs.tenant.rls-enabled=true`).

## Current state vs the goal

| Capability | Status |
|---|---|
| Shared base: `common`, `api`, `starter-web`, `starter-data` | Done |
| Vertical slices: `user` and `tenant` modules + monolith/user/tenant assemblies | Done |
| Layer boundaries enforced by ArchUnit, CI gates G01-G07 | Done |
| Tenant context + Hibernate multi-tenancy + PG RLS scripts + tenant-aware cache | Done; W04 isolation verified on real PostgreSQL 17.12 (V1–V16: 14 tables / 15 policies). All six paths now have automated cases: five DB paths via `TenantRlsIsolationTest` on Testcontainers PG17 (ADR 0018), cache path via 6 `TenantCacheIsolationTest` cases (ADR 0017). Flyway PostgreSQL module fixed across all nine assemblies. PG19 image still unavailable for a re-run |
| Console domain: `tenant` (control-plane registry) | Done: create/list/get/status-change, global registry, `GlobalEntity`, Flyway V3/V4 |
| Console domain: `auth` (JWT, refresh rotation, revocation, kid rotation) | Done: `xs-api-auth` / `xs-module-auth` / `xs-app-auth`, Flyway V5/V6, ADR 0007 |
| Console domain: `authorization` (permission points, deny by default) | Done: `xs-api-authz` / `xs-module-authz` / `xs-app-authz`, full RBAC (4 tables V11/V12), `@RequirePermission` + interceptor, deny-by-default on annotated endpoints (ADR 0010); `local` / `claims` dual enforcement and optional `AuthzPort` added in ADR 0015 |
| Console domain: `audit` / `config` | Done: `st_audit_event` (append-only, GlobalEntity), `st_config_item` (tenant-private), Flyway V7–V10, ADR 0008; audit instrumentation on user/tenant/auth write paths |
| JWT verification filter + production profile | Done: `JwtTenantFilter` in `xs-module-auth` verifies bearer JWT from `tid` claim when `allow-header=false`; bootstrap auth endpoints remain header-trusted (ADR 0009); `application-prod.yml` added |
| Business domain: `order` (first data-plane slice) | Done: `xs-api-order` / `xs-module-order` / `xs-app-order`, `st_order` + `st_order_item` (V13/V14), amount rollup + `CREATED -> PAID/CANCELLED`, `@RequirePermission` + audit events, dual assembly (ADR 0011). Order placement now optionally validates the customer through `CustomerPort` (ADR 0019) |
| Business domain: `customer` (second data-plane slice) | Done: `xs-api-customer` / `xs-module-customer` / `xs-app-customer` (18089), `st_customer` (V17/V18 RLS), ACTIVE-on-create + activate/disable/changeLevel, 4 permission points + outbox/audit events; proves `api-*` seam reuse and a cross-domain order→customer lookup (ADR 0019) |
| Business domain: `product` (third data-plane slice) | Done: `xs-api-product` / `xs-module-product` / `xs-app-product` (18090), `st_product` (V19/V20 RLS), DRAFT-on-create + on-sale/off-sale/changePrice, 4 permission points + outbox/audit events; adds a second cross-domain order→product lookup and proves the `api-*` seam is reusable a third time (ADR 0020) |
| Remote adapters for `UserPort` / `AuditPort` | Done: `xs-adapter-user-http` / `xs-adapter-audit-http`, HTTP/JSON declarative clients (`@HttpExchange` + `RestClient`), tenant header propagation, local/remote bean switch (ADR 0003); production M2M bearer tokens added in ADR 0015 |
| Outbox + async event delivery | Done: `xs-api-outbox` / `xs-starter-outbox` / `st_outbox_event` (V15/V16), same-transaction append, relay state machine with optimistic claim, manual retry, console endpoints, `OutboxDeliveryPort` pluggable sink (ADR 0012) |
| Service split: `xs-app-console` / `xs-app-order` | Done: console (18088) owns control plane + outbox console; order (18087) owns its local outbox, scheduled relay and remote audit adapter. Two-process smoke verified on H2 and real PG (ADR 0012 / `HTTP_REMOTE_ADAPTER.md`); production two-process chain verified in ADR 0015 |
| TraceId / MDC / observability | Done: framework-free `TraceContext` + `TraceIdFilter` (MDC, `X-Trace-Id` response header, sanitized inbound ids), `ApiResponse.traceId` auto-filled, both remote adapters and the outbox relay propagate/open the context, all nine assemblies log `trace=...` (ADR 0013) |
| Console UI | Done: single-file static page served same-origin by `xs-app-console` at `/`, consuming runtime OpenAPI (tenants / audit / outbox / config / user) and displaying the trace id (ADR 0013). No `admin-ui` Java module, per ADR 0006 |
| Control-plane production hardening | Done: `xs-app-console` `application-prod.yml` (JWT-verified APIs, public static UI), idempotent `PermissionPointSeeder` (7 global permission points, `SET LOCAL ROLE xs_console` on PG), traceId on hand-written 401/403 JSON, UI Bearer Token field, real boot-jar prod smoke (401 -> login -> 403 -> grant -> 200) (ADR 0014) |
| Business-service production identity (ADR 0015) | Done: self-contained JWT `perms` snapshot with `local` / `claims` dual enforcement, optional `AuthzPort`, minimal DB-free `OrderProductionSecurityConfiguration`, M2M service tokens on both remote adapters, `xs-app-order` `application-prod.yml`, and a real two-process console+order prod smoke (401 -> 403 -> stale 403 -> re-login -> 200, remote audit + outbox relay over M2M tokens) |
| Standalone production identity + UI login (ADR 0016) | Done: prod profiles for `auth` / `authz` / `user` / `tenant` / `audit` / `config` with minimal DB-free security assemblies, a built-in console login form, and real boot-jar smokes; all nine assemblies have a prod profile |
| Tenant-aware cache (ADR 0017) | Done: `xs-starter-cache` with `TenantAwareKeyGenerator` (tenant-scoped key + fail-fast), opt-in Caffeine manager installed via `CachingConfigurer`, 6 isolation cases, monolith boot-jar smoke; closes the W04 cache path |
| Automated PostgreSQL RLS isolation (ADR 0018) | Done: `TenantRlsIsolationTest` on Testcontainers PG17-alpine automates the five DB-layer W04 paths (migration baseline / JdbcClient / native / WITH CHECK / batch sentinel) with a plain non-superuser role; `flyway-database-postgresql` added to all nine assemblies (real PG migration fix); 5 cases in `mvn clean verify`, skipped gracefully without Docker |

The framework is a **verified base plus control-plane domains, three real business domains (order + customer + product), a transactional outbox, a working two-service split, end-to-end trace correlation, a static console UI with built-in login, a production-hardened control plane, production-JWT across all ten assemblies, tenant-aware caching, automated real-PostgreSQL RLS isolation, and two cross-domain validation seams (order→customer and order→product)**. Observability here means correlation only (no metrics / tracing exporters). All six W04 isolation paths now have automated cases (five DB paths on real PG17 via Testcontainers, cache via Spring Cache/Caffeine); a PG19 re-run remains open before W04 can turn blocking. Treat the goal above as the target state and grow into it domain by domain.

> **Delivery status (2026-12-05):** main lines #17 (ADR 0015), #18 (ADR 0016), #19 (ADR 0017) and #20 (ADR 0018) are pushed to `origin/main` (`ec526f4..a5b36bf`, 2026-12-04). Main lines #21 (ADR 0019, customer domain + cross-domain validation) and #22 (ADR 0020, product domain + second cross-domain seam) are complete locally and awaiting a push. The upstream baseline `410f353` was joined by a non-destructive `-s ours` merge commit — no history rewritten, no force push, no remote history lost. Current HEAD is always whatever `git rev-parse main` reports. See `DELIVERY_STATUS.md` for the inventory, how the histories were connected and the transport notes.

## Order of work

1. Control plane complete: `tenant`, `auth`, `authorization`, `audit`, `config` and the JWT verification filter are done. Standalone services still use header mode; migrating them to JWT is part of step 3.
2. Done: one real business domain (`order`) end to end using the same vertical-slice template, proving the base is reusable rather than console-specific (ADR 0011).
3. Done: `AuditPort` remote adapter, transactional outbox, `xs-app-console` / `xs-app-order` split and real PostgreSQL verification (PG17.12; PG19 image still pending). Standalone services still use header mode — migrating them to JWT is part of step 4.
4. Done: end-to-end TraceId/MDC correlation, cross-service propagation, a static console UI served by `xs-app-console`, and real dual-process verification (ADR 0013). Metrics / tracing exporters remain out of scope for this step.
5. Done: control-plane production hardening — `xs-app-console` prod JWT profile, idempotent permission-point seeding, trace-aligned 401/403 JSON, public static UI with a Bearer Token field, and a real boot-jar end-to-end smoke (ADR 0014). A built-in UI login page was later delivered in step 7.
6. Done: business-service production identity — self-contained JWT permission snapshots, claims-mode RBAC for a service with no authorization store, M2M service tokens for internal calls, the `xs-app-order` prod assembly and a real two-process prod smoke (ADR 0015).
7. Done: production identity for all remaining standalone assemblies and a built-in console login (ADR 0016) — prod profiles for `auth` (issuer, bootstrap login), `authz` (local RBAC), `user` (claims RBAC), and `tenant`/`audit`/`config` (verify-only), each with a minimal DB-free security assembly; a console login form that obtains and persists a JWT locally; and real boot-jar smokes covering all services plus a console+user claims chain. All nine assemblies now have a prod profile.
8. Done: tenant-aware caching (ADR 0017) — `xs-starter-cache` with a tenant-scoped key generator and fail-fast on missing tenant, opt-in Caffeine manager installed through `CachingConfigurer`, 6 isolation cases plus a monolith boot-jar smoke, closing the W04 cache path.
9. Done: automated real-PostgreSQL RLS isolation (ADR 0018) — `TenantRlsIsolationTest` on Testcontainers PG17-alpine automates the five DB-layer W04 paths with a plain non-superuser role, closing the gap left by H2-only `mvn clean verify`; the missing Flyway PostgreSQL module was added to all nine assemblies (a real production fix). Remaining for W04: a PG19 re-run to turn the gate blocking.
10. Done: customer business domain (ADR 0019) — `xs-api-customer` / `xs-module-customer` / `xs-app-customer` as a second reusable slice; `st_customer` V17/V18 RLS; order placement optionally validates the customer via `CustomerPort` (opt-in switch, default on), proving cross-domain `api-*` reuse. Also fixed `GlobalExceptionHandler` so Bean Validation failures return 400 instead of 500. 95 tests, 9 specs / 33 paths / 42 operations.
11. Done: product business domain (ADR 0020) — `xs-api-product` / `xs-module-product` / `xs-app-product` as a third reusable slice; `st_product` V19/V20 RLS; DRAFT-on-create + on-sale/off-sale/changePrice; order placement optionally validates an `orderProductId` through `ProductPort` (opt-in switch, default on, blank skips), proving a second cross-domain seam. 105 tests, 10 specs / 38 paths / 48 operations.

Each step must keep `bash scripts/ci/verify.sh` green.

## Decided calibers

The five boundary-changing questions are now settled in `ADR 0006`:

| # | 口径 | 决定 |
|---|---|---|
| 1 | 租户身份来源 | Dev: `X-Tenant-Id` header. Prod: JWT claim issued by the internal `auth` domain; external IdP federation later |
| 2 | 控制台范围 | `tenant` / `user` / `auth` / `authorization` / `audit` / `config` only; registry, config distribution and gateway rules stay outside this repo |
| 3 | 管理台 UI | Separate frontend consuming OpenAPI; no `admin-ui` module here (delivered as a static page served by `xs-app-console`, ADR 0013; hardened for production with a Bearer Token field in ADR 0014) |
| 4 | 单体数据库拓扑 | One database, one schema, `st_` / `sv_` prefixes; no schema-per-domain |
| 5 | 首个业务域 | `order` |

Remote calls are HTTP/JSON only; gRPC was benchmarked and rejected in `ADR 0003`.

See `ADR 0005` for the console/business module record, `MODULE_CATALOG.md` for the initial module inventory, and `CI_GATES.md` for the enforced gates.
