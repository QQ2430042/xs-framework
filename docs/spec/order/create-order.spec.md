# GWT spec: create and manage an order (first business domain)

Domain: `order` · ADR 0011 · Flyway V13/V14

## Feature: Create an order with line items

### Scenario: Amount is rolled up from line items in one transaction
- **GIVEN** a tenant context (`X-Tenant-Id` in dev, verified JWT `tid` in prod)
- **WHEN** `POST /api/v1/orders` with `orderCustomerId`, `orderRemark` and two items (`2 x 10.00`, `3 x 5.50`)
- **THEN** returns `code=0` with `orderCode` (OD prefix, 16 chars) and `orderStatus=CREATED`
- **AND** `orderTotalAmount = 36.50` (2*10.00 + 3*5.50)
- **AND** `orderItems` has 2 entries, each with `itemLineAmount` = `itemUnitPrice * itemQuantity` (scale 2)
- **AND** header and lines are persisted atomically; `tenantId` equals the resolved tenant

### Scenario: Invalid line items are rejected before any write
- **GIVEN** a tenant context
- **WHEN** creating an order with an empty item list
- **THEN** returns `code=ORDER_ITEMS_REQUIRED` (HTTP 400) and no order is created
- **WHEN** creating an order with `itemQuantity = 0` or a negative `itemUnitPrice`
- **THEN** returns `code=ORDER_ITEM_QUANTITY_INVALID` / `ORDER_ITEM_PRICE_INVALID` (HTTP 400)

### Scenario: Tenant isolation
- **GIVEN** an order created in tenant A
- **WHEN** tenant B calls `GET /api/v1/orders/{orderId}`
- **THEN** returns `code=NOT_FOUND` (HTTP 404)
- **AND** `GET /api/v1/orders` in tenant B does not contain tenant A's order

## Feature: Read orders

### Scenario: Get and list
- **GIVEN** several orders in the current tenant
- **WHEN** `GET /api/v1/orders` and `GET /api/v1/orders/{orderId}`
- **THEN** each response `code=0` and includes the full `orderItems` list

## Feature: State machine

### Scenario: Pay a created order
- **GIVEN** a `CREATED` order
- **WHEN** `POST /api/v1/orders/{orderId}/pay`
- **THEN** returns `code=0` with `orderStatus=PAID`

### Scenario: Illegal transition is rejected
- **GIVEN** a `PAID` order
- **WHEN** `POST /api/v1/orders/{orderId}/pay` again, or `/cancel` on it
- **THEN** returns `code=ORDER_STATUS_CONFLICT` (HTTP 400) and the status stays `PAID`

### Scenario: Cancel a created order
- **GIVEN** a `CREATED` order
- **WHEN** `POST /api/v1/orders/{orderId}/cancel`
- **THEN** returns `code=0` with `orderStatus=CANCELLED`

## Feature: Control-plane reuse (full chain)

### Scenario: Audit events are appended on writes
- **GIVEN** the audit module is assembled (monolith)
- **WHEN** an order is created, paid or cancelled
- **THEN** an `ORDER_CREATED` / `ORDER_PAID` / `ORDER_CANCELLED` audit event is visible via `GET /api/v1/audit-events`
- **AND** audit failure never fails the business operation (best-effort `ObjectProvider`)

### Scenario: Deny-by-default in production JWT mode
- **GIVEN** `xs.tenant.allow-header=false` and a valid JWT whose `sub` has no `order:create` grant
- **WHEN** `POST /api/v1/orders`
- **THEN** returns HTTP 403 with `code=FORBIDDEN`
- **AND** a spoofed `X-Tenant-Id` header cannot change the tenant taken from the JWT
- **WHEN** an `order:create` grant is seeded through the service layer and the same JWT is reused
- **THEN** returns `code=0` and `tenantId` equals the verified `tid` claim

### Scenario: Dev header mode stays open
- **GIVEN** dev mode (`allow-header=true`, no JWT principal)
- **WHEN** calling an annotated order endpoint with `X-Tenant-Id`
- **THEN** authorization is not enforced (interceptor skips when no `AuthPrincipal`)
- **AND** the endpoint keeps its existing behaviour

## Feature: Dual assembly
- **GIVEN** the same `xs-module-order` jar
- **WHEN** assembled into `xs-app-monolith` or `xs-app-order` (18087)
- **THEN** the same endpoints and Flyway V13 tables work in both
- **AND** the standalone service remains dev header mode (no JWT filter / authz interceptor / audit bean)
