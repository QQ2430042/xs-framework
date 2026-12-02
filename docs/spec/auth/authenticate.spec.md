# AUTH-001 Authenticate and manage token lifecycle

Version: 1.0.0

## Actor

A tenant-scoped principal authenticating to the platform.

## Preconditions

- The tenant is active and `X-Tenant-Id` is present on every token endpoint.
- At least one signing key is marked ACTIVE in `st_auth_key` and its secret is supplied via `XS_AUTH_KEYS`.

## Given / When / Then

```gherkin
Scenario: Login with valid credentials
  Given tenant "tenant-1" is active
  And   a credential for username "zhangsan" exists in tenant "tenant-1" with status ACTIVE
  When  POST /api/v1/auth/login is called with username "zhangsan" and a matching password
  Then  the response code is "0"
  And   the response contains an accessToken, refreshToken, kid and expiresIn
  And   the accessToken is a signed JWT whose header kid matches the ACTIVE key
  And   the JWT claims sub = user_id, tid = "tenant-1"
  And   a st_refresh_token row exists with token_hash = SHA-256(refreshToken), revoked_at IS NULL

Scenario: Login with an invalid password
  Given a credential for username "zhangsan" exists in tenant "tenant-1"
  When  POST /api/v1/auth/login is called with a wrong password
  Then  the response code is "INVALID_CREDENTIALS"
  And   no refresh-token row is written

Scenario: Login for a suspended credential
  Given the credential for username "zhangsan" has status SUSPENDED
  When  POST /api/v1/auth/login is called
  Then  the response code is "INVALID_CREDENTIALS"

Scenario: Refresh rotates the token
  Given an active refresh token T1 exists in tenant "tenant-1" with family_id F
  When  POST /api/v1/auth/refresh is called with T1 and X-Tenant-Id "tenant-1"
  Then  the response code is "0"
  And   a new accessToken and refreshToken T2 are returned
  And   T1 is marked revoked with replaced_by = T2.token_id
  And   T2 keeps family_id F

Scenario: Replay of a revoked refresh token revokes the family
  Given refresh token T1 in family F was already revoked and replaced by T2
  When  POST /api/v1/auth/refresh is called again with T1
  Then  the response code is "TOKEN_REVOKED"
  And   every token in family F is marked revoked, including T2

Scenario: Refresh without tenant context
  Given an active refresh token exists
  When  POST /api/v1/auth/refresh is called without X-Tenant-Id
  Then  the response code is "TENANT_REQUIRED"
  And   no token is rotated

Scenario: Logout revokes the token
  Given an active refresh token T exists in tenant "tenant-1"
  When  POST /api/v1/auth/logout is called with T and X-Tenant-Id "tenant-1"
  Then  the response code is "0"
  And   T is marked revoked
  And   a subsequent refresh with T returns "TOKEN_REVOKED"

Scenario: Verify an access token signed by a rotated key
  Given key K1 is ROTATED and key K2 is ACTIVE
  And   an access token was previously signed by K1 and is not expired
  When  that access token is presented for tenant resolution
  Then  it verifies successfully using the K1 secret from XS_AUTH_KEYS
  And   the tenant is resolved from its tid claim
```

## Out of scope

- Authorization (permission points, role/scope checks, deny by default) is a separate specification.
- External IdP federation and OIDC discovery are out of scope for this slice.
- Credential self-registration is admin/bootstrap only; no public signup endpoint.
