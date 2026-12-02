# Feature: Production identity for standalone services and console login (ADR 0016)

Every standalone assembly must derive tenant identity from a verified JWT in production,
enforce permissions according to the data it owns, and let an operator obtain a JWT from
the console UI without pasting one manually.

## Scenario: The auth issuer keeps bootstrap login usable in production

- **Given** `xs-app-auth` is started with `--spring.profiles.active=prod` and a configured `XS_AUTH_KEYS` / bootstrap kid
- **Then** `xs.tenant.allow-header=false` activates the auth module's `JwtTenantFilter`, `JwtSigner`, `SigningKeyProvider` and `ServiceTokenIssuer`
- **When** `POST /api/v1/auth/credentials` and `POST /api/v1/auth/login` are sent with only `X-Tenant-Id` (bootstrap endpoints, no JWT yet)
- **Then** both return HTTP 200 and the access token is a signed JWT with the configured `kid` and the request `tid`
- **When** a non-bootstrap `/api/v1/**` path is requested without a token
- **Then** HTTP 401 with `code = INVALID_TOKEN` is returned

## Scenario: A five-service verification assembly replaces header trust

- **Given** `authz`, `user`, `tenant`, `audit` or `config` is started with `--spring.profiles.active=prod` and the same `XS_AUTH_KEYS`
- **Then** its `*ProductionSecurityConfiguration` (gated on `allow-header=false`) registers only `JwtSigner`, `SigningKeyProvider` and a `JwtTenantFilter` at `HIGHEST_PRECEDENCE + 10`
- **And** `com.xsframework.module.auth` is NOT component-scanned, so no auth repository, controller or seeder is assembled
- **When** a `/api/v1/**` path is requested without a token
- **Then** HTTP 401 with `code = INVALID_TOKEN` is returned
- **When** a valid signed JWT is presented
- **Then** the request reaches the controller and tenant identity comes from the JWT `tid` claim
- **When** dev header mode is active
- **Then** none of these beans exist and the header-trust behavior is unchanged

## Scenario: Enforcement mode follows data ownership

- **Given** `xs-app-authz` owns the RBAC tables
- **When** an annotated authz endpoint is called with a verified principal
- **Then** `AuthorizationInterceptor` uses `local` mode (default) and checks the local `AuthzPort` in real time
- **And** `xs.authz.enforcement` is not set by the prod profile
- **Given** `xs-app-user` owns only user tables
- **When** `POST /api/v1/users` is called with a JWT whose snapshot lacks `user:create`
- **Then** HTTP 403 `FORBIDDEN` is returned from `claims` mode with no cross-database lookup
- **Given** `tenant`, `audit` or `config` has no `@RequirePermission` endpoints
- **When** production mode is active
- **Then** no RBAC interceptor is registered; only JWT verification is applied

## Scenario: Two-process claims chain (console + user)

- **Given** `xs-app-console` and `xs-app-user` are both started with `--spring.profiles.active=prod` and the same `XS_AUTH_KEYS`
- **When** a user logs in before any grant and its token calls `POST /api/v1/users`
- **Then** the user service returns HTTP 403 (empty permission snapshot)
- **When** `user:create` is granted through the console's JWT-protected authz endpoints and the **same** token is reused
- **Then** the user service still returns 403 — the snapshot is immutable
- **When** the user logs in again and the refreshed token is sent
- **Then** its `perms` claim contains `user:create` and `POST /api/v1/users` returns HTTP 200

## Scenario: Console UI built-in login

- **Given** a browser loads `/index.html` from `xs-app-console`
- **Then** the page exposes a login form with username, password and tenant fields and a `登录并获取 JWT` action
- **When** the operator submits valid credentials and tenant
- **Then** the page POSTs `/api/v1/auth/login` with `X-Tenant-Id`, stores the returned `accessToken` in `localStorage` under `xs.console.accessToken`, fills the Bearer Token field and refreshes all panels
- **When** the page is reloaded
- **Then** the cached token is restored automatically
- **When** the operator clears the token
- **Then** the local storage entry is removed and manual token entry remains available

## Scenario: Profile responsibilities and contracts

- **Given** any standalone `application-prod.yml`
- **Then** it sets `allow-header=false` and `signing-keys=${XS_AUTH_KEYS:}` but NOT `rls-enabled` (owned by `application-pg.yml`) and NOT a conflicting `xs.authz.enforcement`
- **And** no controller, path, schema or migration changed: G05/G06/G07 stay at `8 specs / 28 paths / 36 operations` with zero runtime drift
