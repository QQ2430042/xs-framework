# Feature: Control-plane production profile (ADR 0014)

The control-plane service must be usable with header trust disabled: identity comes
from a signed JWT, permission checks are enforced, and the permission dictionary is
available without manual SQL.

## Scenario: The production profile disables header trust

- **Given** `xs-app-console` is started with `--spring.profiles.active=prod`
- **Then** `xs.tenant.allow-header` is false and `JwtTenantFilter` is registered
- **And** `xs.authz.seed-permissions` is true so the dictionary is seeded on startup
- **But** `rls-enabled` is not set by the prod profile — it belongs to `application-pg.yml`, so an H2 datasource is not wrapped in `TenantRlsDataSource`

## Scenario: Static console assets stay reachable, APIs do not

- **Given** the prod profile is active
- **When** `GET /` and `GET /index.html` are requested without a token
- **Then** HTML is returned with HTTP 200
- **And** the response still carries `X-Trace-Id`
- **When** `GET /api/v1/outbox-events` is requested without a token
- **Then** HTTP 401 with `code = INVALID_TOKEN` is returned
- **And** no `/api/v1/*` path was added to the bootstrap whitelist

## Scenario: A missing bearer token carries the trace id

- **Given** a request with `X-Trace-Id: trace-401`
- **When** `GET /api/v1/outbox-events` is sent without `Authorization`
- **Then** the HTTP status is 401
- **And** the JSON `traceId` is `trace-401`
- **And** the `X-Trace-Id` response header is `trace-401`

## Scenario: Deny by default, then grant

- **Given** a credential was created through the header-trusted bootstrap endpoint
- **And** a JWT was obtained from `POST /api/v1/auth/login`
- **When** `GET /api/v1/outbox-events` is sent with that JWT and `X-Trace-Id: trace-403`
- **Then** HTTP 403 with `code = FORBIDDEN` and `traceId = trace-403` is returned
- **When** an operator uses the JWT-protected `/api/v1/authz` endpoints to create a role, bind the seeded `outbox:read` permission point and bind the user (JWT `sub`)
- **And** `GET /api/v1/outbox-events` is sent again with `X-Trace-Id: trace-200`
- **Then** HTTP 200 with `code = 0` and `traceId = trace-200` is returned

## Scenario: Permission seeding is idempotent and role-aware

- **Given** `xs.authz.seed-permissions=true`
- **When** the application starts
- **Then** the seven declared keys (`user:create`, `order:create`, `order:pay`, `order:cancel`, `outbox:read`, `outbox:dispatch`, `outbox:retry`) exist in `st_permission_point`
- **And** running the seeder again inserts zero rows
- **And** on PostgreSQL the insert runs inside a transaction that first executes `SET LOCAL ROLE xs_console`
- **And** on H2 no role switch is attempted
- **And** if the `xs_console` grant is missing on PostgreSQL, a warning is logged and startup is not blocked
- **But** no tenant-private roles or user bindings are created by the seeder

## Scenario: The UI consumes a token in production

- **Given** the console page is open in JWT mode
- **When** an operator pastes the access token into the Bearer Token field
- **Then** every UI API request includes `Authorization: Bearer <token>`
- **And** the status bar shows the response header and JSON `traceId` side by side
- **But** the page itself has no login form — the token is supplied out of band
