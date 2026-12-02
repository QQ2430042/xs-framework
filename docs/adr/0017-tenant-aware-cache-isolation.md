# ADR 0017: Tenant-aware caching (W04 cache path)

- Status: Accepted
- Related: ADR 0003 (multi-tenancy), ADR 0011 (RLS), CI_GATES W04 (six-path isolation matrix)
- Delivered as: FP1 (`xs-starter-cache` module + key generator + Caffeine auto-config), FP2 (isolation integration tests), FP3 (monolith assembly + real boot-jar smoke), FP4 (docs + gates)

## Context

The W04 tenant-isolation matrix has six access paths: REST, JPQL, native query, JdbcClient, batch job and **cache**. Five were verified on real PostgreSQL 17.12; the cache path was the only unimplemented cell — the repository had no `@Cacheable`, no `CacheManager` and no cache dependency. This is a real gap: the moment any service adds a cache, a default Spring `SimpleKeyGenerator` would key entries by method arguments alone, so tenant A's cached result would be served to tenant B with identical arguments — a cross-tenant data leak that bypasses RLS entirely (the cache lives above the datasource).

Two facts shaped the design:

1. `TenantContext` is a framework-free ThreadLocal in `xs-common-core` with `require()` (throws `TENANT_REQUIRED` when absent) and `call(tenantId, ...)`. It is the single source of tenant identity for every request.
2. Spring Cache replaces its default `KeyGenerator` only through a `CachingConfigurer` bean; merely declaring a `KeyGenerator` bean is not enough. The cache starter must implement `CachingConfigurer` to actually install tenant-aware keys.

## Decision

1. **New horizontal starter `xs-starter-cache`** (FP1), depending on `xs-common-core`, `spring-boot-starter-cache` and `caffeine` (version managed by the imported Boot BOM — no explicit version pin). Registered via `AutoConfiguration.imports`. It is a capability provider, not a behavior change: no production code currently has `@Cacheable`.

2. **Opt-in switch.** `CacheAutoConfiguration` is gated on `@ConditionalOnProperty(prefix = "xs.cache", name = "enabled", havingValue = "true")`. Caching is off by default; `xs-app-monolith` exposes `xs.cache.enabled` bound to `XS_CACHE_ENABLED` (default `false`). Adding the starter to an assembly has zero side effects until the switch is on.

3. **Tenant-scoped keys, fail-fast when absent.** `TenantAwareKeyGenerator.generate` returns `tenantId + "|" + SimpleKey[args...]`, with `tenantId` from `TenantContext.require()`. There is deliberately **no** sentinel/global fallback: a cache entry keyed without a tenant would be readable by every tenant. Callers legitimately outside a request (e.g. the outbox relay discovery running at sentinel `__none__`) must not use `@Cacheable`; fail-fast makes an accidental violation loud instead of leaking.

4. **Caffeine cache manager.** When enabled, a bounded (10,000 entries), expiring (300 s) `CaffeineCacheManager` is registered with `@ConditionalOnMissingBean(CacheManager.class)`, so an assembly may still supply its own manager. `CacheAutoConfiguration implements CachingConfigurer` and overrides `keyGenerator()` so the infrastructure installs `TenantAwareKeyGenerator` for every `@Cacheable` without per-method configuration.

5. **Verification by behavior, not bean inspection.** `TenantCacheIsolationTest` uses `ApplicationContextRunner` loading only `CacheAutoConfiguration` (no assembly profile leaks in). Its `@Cacheable` method omits `key` so the infrastructure key generator is exercised. Assertions: same tenant + same argument hits cache; different tenants + same argument never share a value; switching back to the original tenant still finds its entry; missing tenant throws `TENANT_REQUIRED`. A real boot-jar smoke confirms both `XS_CACHE_ENABLED=false` and `=true` boots serve dev business traffic normally (zero side effects).

6. **Contracts untouched.** No controller, path, schema, migration or OpenAPI change. G05/G06/G07 stay at `8 specs / 28 paths / 36 operations` with zero drift. G03 baseline grows by the `xs-starter-cache` module and its Caffeine / Spring Cache dependencies.

## Consequences

- The W04 cache path is now implemented and verified; all six paths have a working implementation (five on real PG, cache via H2/Spring Cache infrastructure). W04 stays **observational** until the PG19 re-run and固化 of the other five paths as automated cases.
- Any future `@Cacheable` in any assembly that opts in is tenant-safe by default: identical method arguments in two tenants produce two entries.
- Cache keys carry the tenant id, so a tenant switch can never read a stale entry from another tenant; entries expire after 300 s and the cache is bounded to 10,000 entries.
- Because keys are fail-fast, background jobs with no request tenant cannot use `@Cacheable`; they must pass tenant identity explicitly (same discipline as the outbox relay).
- Test suite grows to **80 tests** (76 integration + 4 ArchUnit): six new `TenantCacheIsolationTest` cases.
- W03 (OWASP), W05 (Docker smoke), a real outbox broker and a PG19 environment remain open.
