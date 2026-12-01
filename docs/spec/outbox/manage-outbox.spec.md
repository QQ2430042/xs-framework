# GWT spec: transactional outbox and relay console

Domain: `outbox` · ADR 0003 / ADR 0012 · Flyway V15/V16

## Feature: Stage a domain event in the business transaction

### Scenario: A business write stages an event atomically
- **GIVEN** a tenant context (`X-Tenant-Id` in dev, verified JWT `tid` in prod)
- **AND** the outbox starter is assembled (monolith / console)
- **WHEN** `POST /api/v1/orders` succeeds
- **THEN** one `st_outbox_event` row is written with `deliveryStatusCode=PENDING`, `deliveryAttemptCount=0`
- **AND** `eventTypeCode=ORDER_CREATED`, `aggregateTypeCode=ORDER`, `aggregateId=<orderId>`
- **AND** `outboxEventCode` has the `OE` prefix and `tenantId` equals the resolved tenant
- **AND** `eventPayloadJson` carries `orderId`, `orderCode`, `orderStatus`, `orderTotalAmount`
- **AND** the business row and the outbox row are in the same transaction

### Scenario: A rolled-back transaction leaves no event
- **GIVEN** a caller transaction that appends an event and then rolls back
- **WHEN** the transaction is marked rollback-only
- **THEN** no `st_outbox_event` row with that `eventId` is visible
- **AND** an `append` failure propagates (unlike audit) and rolls the business write back

### Scenario: Invalid business input writes nothing
- **GIVEN** a tenant context
- **WHEN** `POST /api/v1/orders` with an empty item list
- **THEN** returns `code=ORDER_ITEMS_REQUIRED` (HTTP 400) and no outbox event is added

## Feature: Relay state machine

### Scenario: Successful delivery publishes
- **GIVEN** a `PENDING` event with `nextRetryAt <= now`
- **WHEN** `POST /api/v1/outbox-events/dispatch`
- **THEN** returns `code=0` with `publishedCount >= 1`
- **AND** the event becomes `PUBLISHED`, `deliveryAttemptCount=1`, `publishedAt` set, `lastErrorMessage` null

### Scenario: Failure with attempts left requeues
- **GIVEN** `xs.outbox.max-delivery-attempts=2`, `retry-backoff-seconds=0` and a failing delivery sink
- **WHEN** dispatch runs once
- **THEN** `retriedCount >= 1` and the event stays `PENDING` with `deliveryAttemptCount=1`
- **AND** `nextRetryAt` and `lastErrorMessage` are set, `publishedAt` is null

### Scenario: Exhausted attempts fail, manual retry requeues
- **GIVEN** the same failing sink and a second dispatch
- **THEN** `failedCount >= 1` and the event becomes `FAILED` with `deliveryAttemptCount=2`
- **WHEN** `POST /api/v1/outbox-events/{outboxEventId}/retry`
- **THEN** returns `code=0` with `deliveryStatusCode=PENDING`, `deliveryAttemptCount=0`
- **AND** `lastErrorMessage` and `publishedAt` are cleared

### Scenario: Retry is guarded
- **GIVEN** an event that is not `FAILED`
- **WHEN** `POST /api/v1/outbox-events/{outboxEventId}/retry`
- **THEN** returns `code=OUTBOX_RETRY_NOT_ALLOWED` (HTTP 400)

## Feature: Console inspection and tenant isolation

### Scenario: List and get are tenant scoped
- **GIVEN** an event created in tenant A
- **WHEN** tenant B calls `GET /api/v1/outbox-events`
- **THEN** `data` is empty
- **WHEN** tenant B calls `GET /api/v1/outbox-events/{outboxEventId}` for tenant A's event
- **THEN** returns `code=NOT_FOUND` (HTTP 404)

### Scenario: Missing event
- **GIVEN** a tenant context
- **WHEN** `GET /api/v1/outbox-events/does-not-exist`
- **THEN** returns `code=NOT_FOUND` (HTTP 404)

## Feature: Six-path tenant isolation (W04, real PostgreSQL)

| Path | Mechanism | Verification |
| --- | --- | --- |
| REST | `X-Tenant-Id` / JWT `tid` -> `TenantContext` | console list/get scoped to caller |
| JPQL | Hibernate `@TenantId` on `BaseEntity` | existing domain tests |
| native query | explicit `tenant_id` predicate | outbox repository SQL |
| JdbcClient | explicit `tenant_id` + RLS | `OutboxJdbcRepository` |
| batch job | `TenantContext.call(tenantId, ...)` per tenant | `OutboxRelay.dispatch` |
| cache | tenant-qualified keys | deferred to observability step |

## Feature: Production security

### Scenario: Deny-by-default on console endpoints
- **GIVEN** `xs.tenant.allow-header=false` and a verified JWT principal
- **WHEN** calling an outbox console endpoint without `outbox:read` / `outbox:dispatch` / `outbox:retry`
- **THEN** returns HTTP 403 with `code=FORBIDDEN`
- **AND** the three permission keys must be seeded through the service layer before use (ADR 0010 bootstrap caveat)

### Scenario: Dev header mode stays open
- **GIVEN** dev mode with no `AuthPrincipal`
- **WHEN** calling an annotated outbox endpoint with `X-Tenant-Id`
- **THEN** authorization is not enforced, but RLS-free H2 + explicit `tenant_id` still scope the data
