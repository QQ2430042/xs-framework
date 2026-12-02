# Feature: Tenant-aware cache isolation (ADR 0017)

Every cached value must be scoped to the tenant that produced it. Two tenants calling the
same cacheable method with identical arguments must never observe each other's entries,
and a call with no tenant context must fail fast rather than create a global entry.

## Scenario: Caching is opt-in

- **Given** `xs-starter-cache` is on an assembly's classpath
- **When** `xs.cache.enabled` is absent or `false`
- **Then** no `CacheManager` bean is registered and behavior is unchanged
- **When** `xs.cache.enabled=true`
- **Then** a `CaffeineCacheManager` (bounded 10,000, expire-after-write 300 s) is registered
- **And** the Spring Cache infrastructure uses `TenantAwareKeyGenerator` as its default key generator

## Scenario: Different tenants never share a cached value

- **Given** caching is enabled and a `@Cacheable("default")` method `value(argument)` increments a counter
- **When** tenant-a calls `value("shared-key")` → returns 1
- **And** tenant-b calls `value("shared-key")`
- **Then** tenant-b gets 2, not tenant-a's cached 1, and the counter is 2
- **When** tenant-a calls `value("shared-key")` again
- **Then** it gets its own cached 1 (counter stays 2)

## Scenario: Same tenant hits the cache

- **Given** caching is enabled
- **When** tenant-a calls `value("k")` twice
- **Then** the second call is served from the cache (method body runs once)

## Scenario: No tenant context fails fast

- **Given** caching is enabled and `TenantContext` is empty
- **When** any `@Cacheable` method is called
- **Then** `TenantContext.require()` throws `BusinessException` with `code = TENANT_REQUIRED`
- **And** no global / sentinel cache entry is created

## Scenario: Real assembly has no side effects

- **Given** the `xs-app-monolith` boot jar with `xs-starter-cache` assembled
- **When** started with `XS_CACHE_ENABLED=false` or `XS_CACHE_ENABLED=true`
- **Then** the process starts and `GET /api/v1/tenants` returns HTTP 200 (dev header mode)
- **And** enabling the starter does not alter any existing endpoint contract
