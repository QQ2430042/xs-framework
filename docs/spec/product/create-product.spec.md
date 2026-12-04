# GWT spec: product master data and cross-domain order validation

Domain: `product` · ADR 0020 · Flyway V19/V20

## Feature: Register a product

### Scenario: A new product starts DRAFT with a PD code
- **GIVEN** a tenant context (`X-Tenant-Id` in dev, verified JWT `tid` in prod)
- **WHEN** `POST /api/v1/products` with `productName`, `productCategory`, `productPrice`, `productStock`
- **THEN** returns `code=0` with `productCode` (PD prefix, 16 chars), `productStatus=DRAFT`
- **AND** `GET /api/v1/products/{productId}` returns the same record for the same tenant

### Scenario: Validation
- **GIVEN** a tenant context
- **WHEN** creating a product with a negative `productPrice`
- **THEN** returns `code=PRODUCT_PRICE_INVALID` (HTTP 400)
- **WHEN** creating a product with a negative `productStock`
- **THEN** returns `code=PRODUCT_STOCK_INVALID` (HTTP 400)
- **WHEN** creating a product with a blank `productName`
- **THEN** returns HTTP 400 `VALIDATION_ERROR`

## Feature: Lifecycle and price

### Scenario: On-sale and off-sale flip status with guards
- **GIVEN** a DRAFT product
- **WHEN** `POST /api/v1/products/{id}/on-sale`
- **THEN** `productStatus=ON_SALE`
- **WHEN** `POST /api/v1/products/{id}/on-sale` again
- **THEN** HTTP 400 `PRODUCT_STATUS_CONFLICT`
- **WHEN** `POST /api/v1/products/{id}/off-sale`
- **THEN** `productStatus=OFF_SALE`

### Scenario: Price change
- **GIVEN** a product
- **WHEN** `PATCH /api/v1/products/{id}/price?productPrice=79.50`
- **THEN** `productPrice=79.50`
- **WHEN** changing to a negative price
- **THEN** HTTP 400 `PRODUCT_PRICE_INVALID`

## Feature: Tenant isolation and events

### Scenario: Cross-tenant read is denied
- **GIVEN** a product in tenant A
- **WHEN** tenant B calls `GET /api/v1/products/{productId}`
- **THEN** returns `code=NOT_FOUND` (HTTP 404)

### Scenario: Writes stage an outbox event and audit record
- **GIVEN** a tenant context
- **WHEN** a product is created
- **THEN** a `PRODUCT_CREATED` outbox event is visible via `GET /api/v1/outbox-events`
- **AND** a best-effort audit record is appended (audit failure never fails the business write)

## Feature: Cross-domain order validation (opt-in)

### Scenario: An ON_SALE product can be ordered
- **GIVEN** `xs.product.order-validation-enabled=true` and an ON_SALE product
- **WHEN** `POST /api/v1/orders` with `orderProductId` = that product id
- **THEN** the order is created (HTTP 200)
- **AND** order resolves the product through `ProductPort` only (api-* seam, no impl import)

### Scenario: Unknown or non-ON_SALE product is rejected
- **GIVEN** validation enabled
- **WHEN** placing an order with a non-existent product id
- **THEN** HTTP 404 `NOT_FOUND`, no order created
- **WHEN** placing an order with a DRAFT/OFF_SALE product id
- **THEN** HTTP 400 `PRODUCT_NOT_ON_SALE`, no order created

### Scenario: Validation skipped when reference is absent
- **GIVEN** an order without `orderProductId`
- **WHEN** placing the order
- **THEN** product validation is skipped (backward compatible with legacy callers)
