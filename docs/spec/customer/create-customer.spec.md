# GWT spec: customer master data and cross-domain validation

Domain: `customer` · ADR 0019 · Flyway V17/V18

## Feature: Register a customer

### Scenario: A new customer starts ACTIVE with a CU code
- **GIVEN** a tenant context (`X-Tenant-Id` in dev, verified JWT `tid` in prod)
- **WHEN** `POST /api/v1/customers` with `customerName`, `customerLevel=VIP`, phone and email
- **THEN** returns `code=0` with `customerCode` (CU prefix, 16 chars), `customerStatus=ACTIVE`, `customerLevel=VIP`
- **AND** `GET /api/v1/customers/{customerId}` returns the same record for the same tenant

### Scenario: Default level and validation
- **GIVEN** a tenant context
- **WHEN** creating a customer with an unsupported `customerLevel` (e.g. PLATINUM)
- **THEN** returns `code=CUSTOMER_LEVEL_INVALID` (HTTP 400)
- **WHEN** creating a customer with a blank `customerName`
- **THEN** returns HTTP 400 `VALIDATION_ERROR` (Bean Validation handled as a client error)

## Feature: Lifecycle and level

### Scenario: Disable and activate flip status
- **GIVEN** an ACTIVE customer
- **WHEN** `POST /api/v1/customers/{id}/disable`
- **THEN** `customerStatus=DISABLED`
- **WHEN** `POST /api/v1/customers/{id}/activate`
- **THEN** `customerStatus=ACTIVE`

### Scenario: Level change
- **GIVEN** a customer
- **WHEN** `PATCH /api/v1/customers/{id}/level?customerLevel=SVIP`
- **THEN** `customerLevel=SVIP`
- **WHEN** changing to an unsupported level
- **THEN** HTTP 400 `CUSTOMER_LEVEL_INVALID`

## Feature: Tenant isolation and events

### Scenario: Cross-tenant read is denied
- **GIVEN** a customer in tenant A
- **WHEN** tenant B calls `GET /api/v1/customers/{customerId}`
- **THEN** returns `code=NOT_FOUND` (HTTP 404)

### Scenario: Writes stage an outbox event and audit record
- **GIVEN** a tenant context
- **WHEN** a customer is created
- **THEN** a `CUSTOMER_CREATED` outbox event is visible via `GET /api/v1/outbox-events`
- **AND** a best-effort audit record is appended (audit failure never fails the business write)

## Feature: Cross-domain order validation (opt-in)

### Scenario: An ACTIVE customer can place an order
- **GIVEN** `xs.customer.order-validation-enabled=true` and an ACTIVE customer
- **WHEN** `POST /api/v1/orders` with `orderCustomerId` = that customer id
- **THEN** the order is created (HTTP 200) with `orderCustomerId` preserved
- **AND** order resolves the customer through `CustomerPort` only (api-* seam, no impl import)

### Scenario: Unknown or DISABLED customer is rejected
- **GIVEN** validation enabled
- **WHEN** placing an order with a non-existent customer id
- **THEN** HTTP 404 `NOT_FOUND`, no order created
- **WHEN** placing an order with a DISABLED customer id
- **THEN** HTTP 400 `CUSTOMER_NOT_ACTIVE`, no order created

### Scenario: Validation disabled keeps legacy behaviour
- **GIVEN** `xs.customer.order-validation-enabled=false`
- **WHEN** placing an order with an arbitrary `orderCustomerId` (e.g. `customer-001`)
- **THEN** the order is created as before (backward compatible)
