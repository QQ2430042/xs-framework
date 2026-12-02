# Feature: Business-service JWT identity and M2M service tokens (ADR 0015)

A standalone business service must verify the same signed identity as the control plane,
enforce RBAC without owning an authorization database, and authenticate its internal
service-to-service calls without forwarding a user's authority.

## Scenario: A signed permission snapshot travels with the access token

- **Given** a user has been granted `order:create` in the control plane
- **When** `POST /api/v1/auth/login` issues the access token
- **Then** the JWT payload carries a `perms` claim containing `order:create`
- **And** `JwtSigner.verify` returns the same permission list
- **And** the token also carries `sub`, `tid`, `jti`, `iat` and `exp`

## Scenario: Legacy and empty snapshots stay verifiable

- **Given** a token issued by the 7-argument `sign(...)` (no permission list)
- **When** it is verified
- **Then** `permissions` is an empty list and no `perms` field was written
- **And** an explicitly empty permission list also writes no `perms` field
- **Given** the payload of a token with `perms` is modified
- **When** verification runs
- **Then** the HS256 signature check rejects it with `INVALID_TOKEN`

## Scenario: Claims enforcement uses only the snapshot

- **Given** `xs.authz.enforcement=claims` and a verified principal with an empty snapshot
- **When** an endpoint annotated `@RequirePermission("user:create")` is called
- **Then** HTTP 403 with `code = FORBIDDEN` is returned
- **When** the operator grants `user:create` in the local store and the **same** token is reused
- **Then** HTTP 403 is still returned — the store was not consulted
- **When** the user logs in again so the snapshot is re-issued
- **Then** the same endpoint returns HTTP 200

## Scenario: Local enforcement keeps real-time semantics

- **Given** `xs.authz.enforcement=local` (default)
- **When** a grant is added to the local `AuthzPort` store
- **Then** the **same** token immediately turns from 403 to 200
- **And** when no `AuthzPort` bean exists, `local` mode fails fast with `IllegalStateException` instead of allowing the request

## Scenario: A claims-only assembly needs no authorization store

- **Given** `xs-app-order` has no role/permission tables and no `AuthzPort` bean
- **When** production mode is active (`xs.tenant.allow-header=false`)
- **Then** `OrderProductionSecurityConfiguration` registers only the DB-free security beans
- **And** `com.xsframework.module.auth` / `com.xsframework.module.authz` are not component-scanned, so no control-plane controller, entity or seeder is assembled
- **And** the interceptor decides from the JWT snapshot without any `AuthzPort`
- **When** dev header mode is active
- **Then** none of these beans exist and the previous header-trust behavior is unchanged

## Scenario: Production profile responsibilities

- **Given** `xs-app-order` is started with `--spring.profiles.active=prod`
- **Then** `xs.tenant.allow-header=false`, `xs.auth.signing-keys` comes from `XS_AUTH_KEYS`, and the service subject is `svc:order`
- **And** `rls-enabled` is not set by the prod profile — it belongs to `application-pg.yml`, which must be activated together with `prod` on PostgreSQL
- **And** `xs.authz.enforcement` is not written into the prod profile; claims mode is pinned in the assembly configuration so it cannot override the control plane's default on a shared classpath

## Scenario: M2M service tokens are minimal-privilege

- **Given** production mode and an active tenant context
- **When** an HTTP remote adapter sends a request
- **Then** it adds `Authorization: Bearer <serviceToken>` alongside `X-Tenant-Id` and `X-Trace-Id`
- **And** the token is HS256-signed with the configured key, has `sub = svc:*`, `tid` equal to the active tenant, **empty `perms`** and a TTL of at most 60 seconds
- **When** dev header mode is active (no `ServiceTokenSupplier` bean)
- **Then** no `Authorization` header is added
- **When** there is no tenant context or no signing key
- **Then** no service token is produced

## Scenario: Two-process production chain (console + order)

- **Given** `xs-app-console` and `xs-app-order` are both started with `--spring.profiles.active=prod` and the same `XS_AUTH_KEYS`
- **And** the console seeded its seven permission points on startup
- **When** `POST /api/v1/orders` is sent to the order service without a bearer token and `X-Trace-Id: trace-401`
- **Then** HTTP 401 with `code = INVALID_TOKEN`, `traceId = trace-401` and the matching `X-Trace-Id` response header is returned
- **When** a user JWT with an empty permission snapshot is sent with `X-Trace-Id: trace-403`
- **Then** HTTP 403 with `code = FORBIDDEN` and `traceId = trace-403` is returned
- **When** `order:create` is granted through the console's JWT-protected authz endpoints and the **same** token is reused
- **Then** the order service still returns 403
- **When** the user logs in again and the refreshed JWT is sent with `X-Trace-Id: trace-200`
- **Then** HTTP 200 with `code = 0`, `traceId = trace-200`, and `data.tenantId` taken from the JWT `tid` claim is returned
- **And** `GET /api/v1/audit-events` on the console shows at least one `ORDER_CREATED` event (remote audit write passed the console JWT filter via the M2M token)
- **And** at least one event with actor `OUTBOX_RELAY` appears (the asynchronous relay also used an M2M token)
