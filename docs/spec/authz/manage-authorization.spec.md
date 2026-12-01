# GWT spec: manage authorization (RBAC)

Domain: `authorization` · ADR 0010 · Flyway V11/V12

## Feature: Permission-point management (global control plane)

### Scenario: Create a permission point
- **GIVEN** a control-plane operator
- **WHEN** `POST /api/v1/authz/permission-points` with `{permissionKey, permissionDesc}`
- **THEN** returns `code=0` and a `permissionPointCode` (PP prefix, 16 chars)
- **AND** the permission point is globally visible to all tenants

### Scenario: Duplicate permission key is rejected
- **GIVEN** an existing permission point `user:create`
- **WHEN** creating another with the same `permissionKey`
- **THEN** returns `code=PERMISSION_KEY_EXISTS` (HTTP 400)

## Feature: Role and binding management (tenant-private)

### Scenario: Build a full grant chain
- **GIVEN** a tenant context and a permission point `user:create`
- **WHEN** creating a role, binding the permission to it, and binding a user (JWT sub) to the role
- **THEN** each binding returns `code=0` with a `<domain>_code` (RO/RP/UR prefixes)
- **AND** `hasPermission(userId, tenantId, "user:create")` returns true
- **AND** all bindings are isolated to the tenant via `@TenantId` + PG RLS

### Scenario: Management requires tenant context
- **GIVEN** no `X-Tenant-Id` header and no verified JWT
- **WHEN** `POST /api/v1/authz/roles`
- **THEN** returns `code=TENANT_REQUIRED`

## Feature: Deny-by-default enforcement

### Scenario: Verified principal without grant is denied
- **GIVEN** a valid JWT whose `sub` has no role granting `user:create`
- **WHEN** `POST /api/v1/users` (annotated `@RequirePermission("user:create")`)
- **THEN** returns HTTP 403 with `code=FORBIDDEN`
- **AND** no user is created

### Scenario: Grant enables the endpoint
- **GIVEN** the same principal, after a `user:create` grant is seeded
- **WHEN** `POST /api/v1/users` with the same JWT
- **THEN** returns `code=0` and `tenantId` equals the verified `tid` claim

### Scenario: Header-only dev mode is not enforced
- **GIVEN** dev mode (`allow-header=true`, no JWT principal)
- **WHEN** calling an annotated endpoint with `X-Tenant-Id`
- **THEN** authorization is not enforced (interceptor skips when no `AuthPrincipal`)
- **AND** the endpoint keeps its existing behaviour

## Feature: Identity handoff (no double verification)
- **GIVEN** `JwtTenantFilter` verified the bearer token
- **WHEN** `AuthorizationInterceptor` evaluates a permission
- **THEN** it reads `AuthPrincipal.Value` from the request attribute set by the filter
- **AND** it never re-verifies the JWT signature
