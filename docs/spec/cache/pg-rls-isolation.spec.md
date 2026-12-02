# Feature: Automated PostgreSQL RLS data-path isolation (ADR 0018)

The five data-layer W04 paths (JPQL, native query, JdbcClient, WITH CHECK writes and the
outbox relay's batch-job discovery) must be enforced by PostgreSQL RLS on a real engine,
not only by application-level predicates. These scenarios run against a Testcontainers
PostgreSQL 17 instance with RLS enabled and a plain (non-superuser) application role.

## Scenario: Migrations establish the RLS baseline

- **Given** a fresh PostgreSQL 17 database
- **When** Flyway applies V1–V16 (`common` + `pg` locations)
- **Then** at least 14 `st_` tables and at least 15 RLS policies exist
- **And** tenant tables carry `FORCE ROW LEVEL SECURITY` with tenant policies

## Scenario: JdbcClient path is tenant-scoped

- **Given** tenant-a and tenant-b each have an outbox row
- **When** the plain role reads outbox rows under tenant-a context
- **Then** it sees its own row and never tenant-b's row
- **When** the same read runs under tenant-b context
- **Then** it sees tenant-b's row and never tenant-a's row

## Scenario: Native query with an explicit foreign tenant predicate

- **Given** tenant-b has an outbox row
- **When** the plain role runs a native query under tenant-a context that names `tenant_id = tenant-b`
- **Then** the query returns zero rows (RLS narrows the result even when the predicate names another tenant)

## Scenario: Cross-tenant write is rejected by WITH CHECK

- **Given** the plain role acting under tenant-a context
- **When** it inserts an outbox row whose `tenant_id` is tenant-b
- **Then** PostgreSQL rejects the insert
- **And** the rejection originates from RLS `WITH CHECK` (not from a privilege error)

## Scenario: Batch relay discovery is the only cross-tenant read

- **Given** tenant-a and tenant-b each have a due outbox event
- **When** the plain role runs discovery under the sentinel context `__none__`
- **Then** it enumerates both tenant ids
- **When** it subsequently runs a scoped read under tenant-a context
- **Then** tenant-b's rows remain invisible (discovery does not leak into scoped reads)

## Scenario: Gate resilience without Docker

- **Given** a CI environment with no Docker daemon
- **When** `mvn clean verify` runs
- **Then** this test class is skipped (`disabledWithoutDocker = true`) and the gate stays green
- **And** on a Docker-enabled host the same class runs all five scenarios against real PG
