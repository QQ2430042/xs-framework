# ADR 0009: JWT verification filter and production tenant context

- Status: Accepted
- Related: ADR 0005 (console/business modules), ADR 0006 (caliber 1: tenant identity source), ADR 0007 (auth and JWT)

## Context

ADR 0007 introduced the `auth` domain that issues HS256 access tokens carrying a
`tid` (tenant id) claim. But tokens were only issued, never verified: the framework
still established `TenantContext` exclusively from the `X-Tenant-Id` header via
`TenantContextFilter` in `xs-starter-web`, which is registered only when
`xs.tenant.allow-header=true`. The `pg` / production profile sets
`allow-header=false` and `rls-enabled=true`, so in production no filter established
a tenant context at all — the production profile was explicitly documented as
"not usable yet" in `VISION.md`. This ADR closes that gap.

## Decision

1. **Location — `xs-module-auth`.** A new `JwtTenantFilter` lives in the auth module,
   because the verification primitives (`JwtSigner`, `SigningKeyProvider`) live there.
   Putting it in `xs-starter-web` would force the starter to depend on a domain module
   (inverting the layering and tripping the ArchUnit boundary rules). The module already
   depends on `starter-web`, so the direction stays correct.

2. **Mutually exclusive registration by configuration.**
   - `TenantContextFilter` (starter-web): `@ConditionalOnProperty(xs.tenant.allow-header=true)` — dev.
   - `JwtTenantFilter` (module-auth): `@ConditionalOnProperty(xs.tenant.allow-header=false)` — prod.
   Exactly one is active. Both are `OncePerRequestFilter` with `TenantContext.clear()`
   in a `finally` block; the JWT filter uses `@Order(HIGHEST_PRECEDENCE + 10)`.

3. **Verification path.** For non-bootstrap requests: read `Authorization: Bearer <jwt>`,
   `JwtSigner.readKid()` → `SigningKeyProvider.requireKey(kid)` → `JwtSigner.verify()`,
   then `TenantContext.set(claims.tenantId())`. Any failure writes HTTP **401** with an
   `ApiResponse` whose `code` is `INVALID_TOKEN` / `TOKEN_EXPIRED` / `SIGNING_KEY_UNAVAILABLE`,
   mapped directly from the thrown `BusinessException`. Filters sit before controllers,
   so `GlobalExceptionHandler` cannot be relied upon — the filter writes the body itself.

4. **Bootstrap exception (the unavoidable header trust).** At login time no JWT exists
   yet, and the `auth` credential/token tables are tenant-private (`BaseEntity`), so the
   tenant must be supplied somehow. The following paths stay header-trusted in
   production: `/api/v1/auth/login`, `/refresh`, `/logout`, `/credentials`, `/keys`
   (plus `/v3/api-docs*`, `/swagger-ui*`, `/error`). This is the **only** header trust in
   production and it is scoped to identity bootstrap; every business endpoint ignores
   the header and requires a verified JWT. The alternative — making credentials global
   and deriving tenant from a login request field — would change the ADR 0005/0007
   data model and is deferred. A future external IdP federation (ADR 0006 caliber 1)
   can remove even this exception.

5. **Production profile.** `application-prod.yml` is added as an explicit alias of the
   security posture already present in `application-pg.yml`
   (`allow-header=false`, `rls-enabled=true`). No new datasource semantics.

## Consequences

- `TenantContext` in production now originates from a verified claim, not a client
  header — closing the impersonation hole where any caller could set `X-Tenant-Id`.
- Authorization (ADR next) can now rely on an authenticated identity (`sub` claim) and
  a trustworthy tenant before evaluating permission points.
- The bootstrap endpoints remain a deliberate, documented trust boundary; they must
  never expose tenant-owned business data.
- Standalone services that do not include `xs-module-auth` (e.g. `xs-app-user`,
  `xs-app-tenant`, `xs-app-audit`, `xs-app-config`) still use header mode; migrating
  them to JWT is part of the remote-adapter / service-split work (backlog #14).
