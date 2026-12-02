# ADR 0015: Business-service JWT identity, self-contained permissions and M2M tokens

- Status: Accepted
- Related: ADR 0009 (JWT filter), ADR 0010 (RBAC), ADR 0012 (outbox / service split), ADR 0013 (trace id), ADR 0014 (control-plane hardening), VISION step 6, CI_GATES W04
- Delivered as: FP1 (permission snapshot), FP2 (M2M service tokens), FP3 (order production assembly), FP4 (docs + gates)

## Context

ADR 0014 made the **control plane** usable in production: `xs-app-console` verifies bearer JWTs, seeds the global permission dictionary and returns trace-aligned 401/403 JSON. Every standalone business service, including `xs-app-order`, still ran in dev header mode. Extending the production identity chain to a split business service exposed two structural problems:

1. **No local authorization store.** `xs-app-order` owns only `st_order` / `st_order_item` / `st_outbox_event`. It has no `st_role`, `st_permission_point` or `st_user_role` tables and no `AuthzService` bean. ADR 0010's `local` enforcement queries `AuthzPort.hasPermission(...)` in real time; assembling that path would either fail at startup or make every annotated endpoint (`order:create`, `order:pay`, `order:cancel`) permanently 403. Cross-service or cross-database RBAC lookups were explicitly rejected.
2. **Service-to-service calls need an identity.** Order writes audit events to the console over `xs-adapter-audit-http`, and the outbox relay does the same asynchronously. In production the console's `JwtTenantFilter` rejects every `/api/v1/*` request without a valid bearer token. A user's JWT must not be forwarded for internal machine writes, and a relay thread has no interactive user at all.

The chosen direction was **JWT self-contained permissions** (user-selected, recommended): the control plane embeds the granted permission keys in the signed access token, and a standalone service decides from that snapshot with zero cross-service lookup.

## Decision

1. **Self-contained permission snapshot (`perms` claim).** `JwtSigner` accepts a `List<String>` of permission keys and writes them as a comma-joined `perms` claim inside the HS256-signed payload. `Claims` carries the snapshot back on verification. The 7-argument `sign(...)` remains for legacy tokens and emits no `perms`; a missing or empty claim decodes to `List.of()`. `AuthService` obtains the snapshot through the optional pure-Java `GrantedPermissionsPort` (`xs-api-auth`), implemented by `GrantedPermissionsService` in the authz module — the auth domain never imports the authz module. Login and refresh both re-issue the snapshot.

2. **Two enforcement modes.** `AuthorizationInterceptor` selects by `xs.authz.enforcement`: `local` (default) keeps the real-time control-plane semantics of every pre-ADR-0015 test; `claims` decides from `AuthPrincipal.Value.permissions()` — the verified JWT snapshot. Deny-by-default on annotated endpoints is unchanged in both modes.

3. **Optional `AuthzPort`; claims pinned for standalone services.** The interceptor now takes `ObjectProvider<AuthzPort>`: a claims-only assembly has no such bean and works fine, while `local` mode without a port throws `IllegalStateException` rather than silently allowing a request. `xs-app-order` pins `claims` in its assembly configuration instead of reading the global property, because `local` could never be valid there. Keeping the key out of `application-prod.yml` also prevents that profile file from overriding the control plane's `local` default when several assemblies share a test classpath.

4. **Minimal, DB-free security assembly.** `OrderProductionSecurityConfiguration` is gated on `xs.tenant.allow-header=false` and explicitly registers only: `JwtSigner`, `SigningKeyProvider`, `JwtTenantFilter`, `ServiceTokenIssuer`, a claims-mode `AuthorizationInterceptor`, and a `WebMvcConfigurer` that applies it to `/api/v1/**`. `OrderServiceApplication` deliberately does **not** component-scan `com.xsframework.module.auth` or `com.xsframework.module.authz`: `AuthKeyBootstrap`, `AuthService`, `AuthzService` and `PermissionPointSeeder` all require repositories/entities outside this assembly's `@EntityScan` / `@EnableJpaRepositories`, and scanning them would also expose control-plane controllers on the business service. In dev header mode none of these beans exist and behavior is unchanged.

5. **M2M service tokens.** `ServiceTokenSupplier` is a framework-free seam in `xs-common-core`. `ServiceTokenIssuer` (production only, `allow-header=false`) signs a short-lived JWT with the same HS256 key: distinct `sub=svc:*`, the active tenant as `tid`, **empty `perms`**, and a 60-second TTL. Both `TenantHeaderInterceptor`s inject `Authorization: Bearer <serviceToken>` when a supplier is available and a tenant context exists; in dev header mode `ObjectProvider.getIfAvailable()` is null and no header is added. The token exists solely to pass the console's signature check on internal audit writes (`AuditController` has no `@RequirePermission`); it never carries user authority. `xs-app-order` configures `xs.auth.service-subject=svc:order`.

6. **Profile responsibilities.** `xs-app-order/application-prod.yml` sets `allow-header=false`, `xs.auth.signing-keys=${XS_AUTH_KEYS:}`, service subject and TTL. It sets **neither** `rls-enabled` (owned by `application-pg.yml`, which must be activated together with `prod` on real PostgreSQL) **nor** `xs.authz.enforcement` (pinned in code). On PostgreSQL, activate `prod,pg` together; `application-pg.yml` already requires `allow-header=false`.

7. **Contracts untouched.** No controller, path, schema or migration change. G05/G06/G07 remain at `8 specs / 28 paths / 36 operations` with zero runtime drift; G03's baseline changes only by the two order-module dependencies.

## Consequences

- The control plane and the order service now share one production identity chain: console login → JWT with `perms` → order 401 without a token → 403 with an unprivileged token → console grants `order:create` → **the same token stays 403** (snapshot semantics) → re-login embeds the refreshed snapshot → order 200. `X-Trace-Id` is preserved on 401/403/200.
- Order → console audit writes and the asynchronous outbox relay both pass the console JWT filter using M2M service tokens; a real two-process boot-jar smoke asserts that `ORDER_CREATED` events (including the `OUTBOX_RELAY` actor) actually land in the console audit table, not merely that the order request returned 200 (audit is best-effort and swallows failures).
- Test suite grows from 56 to **73 tests** (69 integration + 4 ArchUnit): 4 snapshot unit tests, 1 claims-enforcement integration test, 6 service-token propagation tests, 6 optional-port unit tests, plus the pre-existing suite.
- Permission changes take effect on the next login/refresh, not immediately. This is the deliberate trade-off for zero cross-database lookup; `local` mode remains available for assemblies that own an authorization store.
- Both sides of a split deployment **must** share the same HS256 keys (`XS_AUTH_KEYS` with the same `kid`) and reasonably synchronized clocks (60-second service-token TTL). A missing key degrades the adapter to header-only, which production will reject with 401.
- Other standalone assemblies (`user` / `tenant` / `auth` / `audit` / `config` / `authz`) remain dev header mode. The console UI still has no built-in login page. W04 (PG19 re-run, cache path), W03 and W05 remain open.
