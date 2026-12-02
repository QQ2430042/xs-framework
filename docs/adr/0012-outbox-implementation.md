# ADR 0012: Transactional outbox implementation

- Status: Accepted
- Related: ADR 0003 (events and remote adapters), ADR 0006 (five architecture calibers), ADR 0010 (RBAC), ADR 0011 (order business domain), VISION (step 3), CI_GATES W04

## Context

ADR 0003 specified the event envelope and the rule that native SQL / JDBC must carry `tenant_id` explicitly, but left the outbox writer unimplemented and required the six-path tenant isolation test before asynchronous events could be enabled. Order (ADR 0011) became the first domain with real write transactions, so it is the natural place to prove that an event can be staged atomically with the business row. Simultaneously, #14 requires service splitting: in a split deployment the order service cannot rely on an in-process audit/console bean, so events must survive the process boundary.

## Decision

1. **One shared outbox table, not one table per domain.** Within an assembly, `st_outbox_event` (Flyway V15) carries `tenant_id` plus `event_type_code` / `aggregate_type_code`, so domains are logically partitioned without multiplying schema objects. ADR 0003 said "an outbox table per domain"; this ADR supersedes that sentence: the same isolation guarantee is achieved by an explicit `tenant_id` predicate on every statement plus RLS, and a per-domain table would duplicate indexes, relay logic and console endpoints for no isolation benefit. All column names stay compound (`outbox_event_id`, `delivery_status_code`, `delivery_attempt_count`, `next_retry_at`, `last_error_message`, ...), per the naming caliber.

2. **Pure JDBC, deliberately no JPA entity.** `OutboxJdbcRepository` uses `JdbcClient`. Hibernate `@TenantId` only applies to entity-managed SQL; the outbox is native SQL, so every statement carries `tenant_id` explicitly (ADR 0003). There is no `BaseEntity` subclass and no `ddl-auto` mapping to validate. `event_payload_json` is `VARCHAR(8192)` in both H2 and PostgreSQL — the same fix applied to audit/config after real PG17 rejected `CLOB`.

3. **`append` joins the caller's transaction.** `OutboxService.append` has no `@Transactional` of its own. `JdbcClient` obtains its connection through `DataSourceUtils`, so it reuses the connection bound by the caller's `JpaTransactionManager`. A business rollback removes the staged event; an outbox write failure propagates and rolls the business write back. This is intentionally different from `AuditPort` (best-effort, swallowed): an event that is silently dropped is worse than a failed write. `xs-module-order` injects `ObjectProvider<OutboxPort>` so an assembly without the starter simply stages nothing.

4. **Relay state machine with an optimistic claim.** `OutboxRelay.dispatch`:
   ```
   PENDING --(deliver ok)------------------> PUBLISHED
   PENDING --(fail, attempts < max)--------> PENDING (attempts+1, nextRetryAt = now + backoff)
   PENDING --(fail, attempts >= max)-------> FAILED
   FAILED  --(manual retry)----------------> PENDING (attempts reset to 0)
   ```
   A conditional `UPDATE ... WHERE delivery_attempt_count = expected` claim prevents two relay instances from double-delivering the same row. `xs.outbox.max-delivery-attempts` (3), `retry-backoff-seconds` (30) and `dispatch-batch-size` (50) are configurable.

5. **Batch-job path opens tenant context explicitly.** The relay does not inherit a `ThreadLocal`. It first discovers the distinct tenants with due events, then processes each one inside `TenantContext.call(tenantId, ...)`. On PostgreSQL, `TenantRlsDataSource` then sets `app.tenant_id` for that connection, satisfying the W04 batch-job path.

6. **Two PostgreSQL RLS policies (V16).** The tenant policy uses `tenant_id = current_setting('app.tenant_id', true)` for `USING` and `WITH CHECK`. A second, tightly scoped `FOR SELECT TO PUBLIC USING (current_setting('app.tenant_id', true) = '__none__')` policy is the relay's discovery channel: it only applies when there is **no** request tenant context (`TenantIdResolver.SENTINEL`), which is exactly the state `OutboxRelay.dispatch` uses to enumerate due tenant ids. It does not weaken tenant isolation:
   - every REST path calls `TenantContext.require()` first, so no request can reach the outbox SQL without a real tenant;
   - the discovery query selects only `DISTINCT tenant_id` (metadata, not event payloads);
   - every subsequent read/write runs inside `TenantContext.call(tenantId, ...)` and carries an explicit `tenant_id` predicate, so it matches only the tenant policy.

   An earlier draft used `TO xs_console USING (true)`; that was wrong for #14's topology because the relay runs in the **business** service, whose login must not hold the console role (that role also unlocks the global tenant/auth-key/permission tables). The sentinel-scoped policy needs no role grants and works for any app login.

7. **Console endpoints with deny-by-default RBAC.** `OutboxController` exposes list / get / dispatch / retry under `/api/v1/outbox-events`, with `@RequirePermission("outbox:read" | "outbox:dispatch" | "outbox:retry")`. Production JWT mode therefore 403s unless the grants are seeded through the service layer (ADR 0010 bootstrap caveat). Dev header mode has no principal and stays open, matching the existing interceptor behavior.

8. **Pluggable delivery sink.** `OutboxDeliveryPort` defaults to `InProcessOutboxDelivery` (log-only in-process publishing). A split deployment replaces this bean with `AuditOutboxDeliveryConfiguration` (`xs.outbox.delivery-mode=remote-audit`), which publishes each staged event through `AuditPort` — in `xs-app-order` that port is the HTTP adapter `xs-adapter-audit-http` pointing at `xs-app-console`. Business code is untouched; only the assembly-level bean changes. `OutboxRelayScheduler` drives `relay.dispatch(0)` every 3 s so no manual HTTP trigger is needed.

9. **Dual assembly, per-service local outbox.** The starter is assembled into `xs-app-monolith`, `xs-app-console` and `xs-app-order`. Each service owns its own database and therefore its own `st_outbox_event` table instance — a cross-service write would break transaction atomicity, so the outbox is always local to the writer. Business modules depend only on `xs-api-outbox`; the starter is an assembly-level concern. Runtime OpenAPI, authored spec `outbox-api.yaml`, G05/G06/G07 and the dependency baseline are kept in sync by `verify.sh`.

## Consequences

- The transactional outbox is now real: order writes stage `ORDER_CREATED` / `ORDER_PAID` / `ORDER_CANCELLED` events in the same transaction. Nine new integration tests cover atomicity, the full failure state machine, retry guards, console tenant isolation, 404 semantics and local/remote `AuditPort` bean selection; the suite totals **33 integration tests + 4 ArchUnit rules = 37 tests**.
- CI gates remain 8/8 green. G06 is `8 specs / 28 paths / 36 operations`; G07 runtime drift stays zero; G05 reports 28 pre-existing warnings and no new ones; the G03 dependency baseline was regenerated for the two new modules, the audit HTTP adapter and the console app.
- End-to-end split verification passed twice: a dual-process smoke (console 18088 + order 18087 on H2) showed create-order → HTTP audit → local `PENDING` → scheduled relay → `PUBLISHED` → HTTP audit again; a real-PG smoke (plain app role, RLS on) showed cross-tenant 404, `WITH CHECK` rejection and relay discovery of 3 due rows via the sentinel channel.
- The outbox has **no broker yet**. The HTTP sink is deliberately narrow: it replays each event as an audit record on the console, which proves the delivery seam but is not a general event bus. Introducing a broker/message queue remains a later decision; the `OutboxDeliveryPort` interface is the only place that would change.
- The three `outbox:*` permission keys are not seeded by a migration (the global permission dictionary is protected by a console-role RLS policy, so a Flyway `INSERT` under the app login would be rejected). They must be seeded through the authz service layer, exactly like the order permissions.
- W04 is verified on PostgreSQL 17.12 in this step (V1–V16: 14 tables / 15 policies; five of six paths). `CI_GATES.md` still names PG19 as the target, so the version discrepancy remains an open documentation item until a PG19 image is available and the cache path is covered.
- A shared outbox table means all domains share one relay batch size and one retention policy; per-domain tuning would later require an `aggregate_type_code` partitioned index rather than separate tables.
