# ADR 0016: Production identity for the remaining standalone services and a built-in console login

- Status: Accepted
- Related: ADR 0009 (JWT filter), ADR 0010 (RBAC), ADR 0011 (multi-tenancy / RLS), ADR 0013 (trace id), ADR 0014 (control-plane hardening), ADR 0015 (business-service JWT identity / M2M), VISION step 7, CI_GATES W04
- Delivered as: FP1 (auth profile), FP2 (authz prod), FP3 (user prod claims), FP4 (tenant/audit/config prod), FP5 (UI login), FP6 (docs + gates)

## Context

ADR 0014 hardened the control plane (`xs-app-console`) and ADR 0015 extended production identity to `xs-app-order`. Nine assemblies exist, but only `console`, `monolith` and `order` had a `prod` profile. The remaining six standalone assemblies — `auth`, `authz`, `user`, `tenant`, `audit`, `config` — still trusted the client-supplied `X-Tenant-Id` header, which is unacceptable in production because any caller could impersonate any tenant. The console UI also had no built-in login: operators had to paste a Bearer token manually.

Two structural facts shaped the design:

1. **`auth` is the identity issuer and component-scans the whole auth module.** Its `JwtTenantFilter`, `JwtSigner`, `SigningKeyProvider` and `ServiceTokenIssuer` are `@Component`s that activate automatically once `xs.tenant.allow-header=false`. Every auth endpoint is an identity-bootstrap endpoint (login / refresh / logout / credentials / keys) already on the filter's header-trusted allow-list, because no JWT exists at login time (ADR 0009).
2. **`authz` / `user` / `tenant` / `audit` / `config` component-scan only their own module**, so none of the JWT verification beans are on their classpath unless the auth module is added as a dependency. They cannot simply component-scan `com.xsframework.module.auth`: `AuthKeyBootstrap` / `AuthService` need auth tables and repositories outside their `@EntityScan`, and scanning would expose control-plane controllers. This is the same constraint ADR 0015 solved for `order`.

## Decision

1. **auth profile only (FP1).** `xs-app-auth/application-prod.yml` sets `allow-header=false`, `xs.auth.signing-keys=${XS_AUTH_KEYS:}`, bootstrap kid and service identity. No new assembly class is needed: the auth module's own `@Component` + `@ConditionalOnProperty(allow-header=false)` beans register the verification chain. A real boot-jar smoke confirms bootstrap login still issues a signed JWT (`kid` / `tid` correct) and any non-bootstrap `/api/v1/**` path without a token returns 401 `INVALID_TOKEN`.

2. **Minimal DB-free security assembly for the other five (FP2–FP4).** Each service adds `xs-module-auth` as a library dependency and registers, in an `*ProductionSecurityConfiguration` gated on `allow-header=false`, only `JwtSigner`, `SigningKeyProvider` and `JwtTenantFilter` (`@Order(HIGHEST_PRECEDENCE + 10)`). No assembly component-scans `module.auth`. In dev header mode none of these beans exist and behavior is unchanged.

3. **Enforcement matches data ownership.**
   - `authz` owns the RBAC tables: its `AuthorizationInterceptor` / `AuthzWebConfiguration` are already scanned from `module.authz` and enforce `local` mode against the local `AuthzPort`. The `xs.authz.enforcement` key is deliberately left unset so the `local` default applies and a shared test classpath cannot override the control plane.
   - `user` owns only user tables: like `order`, it pins `claims` mode in `UserProductionSecurityConfiguration` and registers a `ServiceTokenIssuer` plus a `WebMvcConfigurer`, deciding `user:create` purely from the JWT permission snapshot — no cross-database RBAC lookup.
   - `tenant` / `audit` / `config` have no `@RequirePermission` endpoints: they need only tenant identity from a verified JWT, so the three-piece verification set suffices; no RBAC interceptor is registered.

4. **Profile responsibilities.** Each `application-prod.yml` sets `allow-header=false` and `signing-keys`; it sets **neither** `rls-enabled` (owned by `application-pg.yml`, activated together with `prod` on real PostgreSQL) **nor** a conflicting `xs.authz.enforcement`. Claims mode for `user` and `order` is pinned in code, not in the profile, for the same shared-classpath reason as ADR 0015.

5. **Built-in console login (FP5).** `index.html` gains a login form (username / password / tenant) that POSTs to the bootstrap endpoint `/api/v1/auth/login` with `X-Tenant-Id`, stores the returned `accessToken` in `localStorage` (`xs.console.accessToken`), auto-fills the existing Bearer Token field and restores it on reload. Manual token entry is retained as a fallback. The control plane emits the token with the signed permission snapshot (ADR 0015), so the UI can reach permission-guarded APIs. No controller, path or contract changes.

6. **Contracts untouched.** No controller, path, schema or migration change. G05/G06/G07 remain at `8 specs / 28 paths / 36 operations` with zero runtime drift. G03's baseline grows only by the `xs-module-auth` (and `xs-module-authz` for `user`) dependencies added to the five assemblies.

## Consequences

- All nine assemblies now have a `prod` profile. In production, tenant identity comes from a verified JWT in every service header mode; a client header can no longer impersonate a tenant.
- Real boot-jar smokes verify: (a) auth bootstrap login issues a verifiable JWT and non-bootstrap paths reject missing tokens; (b) all five services return 401 without a token and accept a valid token on public endpoints; (c) a two-process console+user chain proves claims-mode RBAC semantics — an unprivileged token gets 403, granting `user:create` does **not** change the old token (snapshot immutability), and only a re-login 200s. `X-Trace-Id` is preserved throughout.
- The test suite stays at **74 tests** (70 integration + 4 ArchUnit): the FP5 login-form assertion adds one integration test to the previous 73; no other behavior changed.
- Operators can log in from the console UI instead of pasting tokens. Because login is header-trusted bootstrap, the login tenant still comes from the form's `X-Tenant-Id`; permission changes require a re-login to refresh the JWT snapshot.
- Both sides of a split deployment must share the same HS256 `XS_AUTH_KEYS` / `kid`; a missing key makes verification fail and production returns 401.
- W04 (PG19 re-run, cache path), W03 (OWASP), W05 (Docker smoke) remain open. A login page for non-console services and a real outbox broker are still future work.
