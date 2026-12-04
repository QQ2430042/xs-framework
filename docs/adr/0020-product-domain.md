# ADR 0020: Product business domain and a second cross-domain validation seam

- Status: Accepted
- Related: ADR 0003 (ports-and-adapters), ADR 0011 (first business domain / RLS template), ADR 0019 (customer domain + first cross-domain seam), ADR 0018 (PG RLS automation)
- Delivered as: FP1 (`xs-api-product` / `xs-module-product` / `xs-app-product` + V19/V20 migrations), FP2 (monolith + standalone assembly, second order cross-domain check, permission points, error codes), FP3 (integration tests), FP4 (contracts + gates + docs)

## Context

With `order` (ADR 0011) and `customer` (ADR 0019) in place, the framework had two business slices and one proven cross-domain seam (`order → customer`). A third slice is valuable for two reasons: it confirms the `api-*` template is reusable a third time without any framework change, and it gives a second, independent cross-domain check inside order placement — proving that adding a new business dependency is a repeatable, low-risk operation rather than a one-off.

The design was settled autonomously under the user's standing authorisation to keep delivering without re-confirmation, mirroring ADR 0019 so no new boundary question was introduced:

1. A new product is **DRAFT** on creation; `on-sale` / `off-sale` drive the lifecycle, and only an **ON_SALE** product is orderable.
2. Order placement gains an optional `orderProductId`; when present, it is validated as existing and ON_SALE through a port. A blank reference skips the check, preserving every legacy caller.

## Decision

1. **Three modules following the customer/order template.** `xs-api-product` (pure Java: `ProductPort`, `CreateProductCommand`, `ProductView`, `ProductStatus`), `xs-module-product` (`ProductEntity` / `ProductRepository` / `ProductService` / `ProductController`), `xs-app-product` (standalone assembly on port 18090 with dev/H2, pg and prod profiles). Registered in root pom and BOM; the standalone assembly carries the same minimal DB-free production security bean set as customer (claims-mode RBAC, `JwtTenantFilter`, `ServiceTokenIssuer` with `svc:product` subject).

2. **Single tenant-private table `st_product` (V19 common / V20 pg RLS).** Columns: `product_id` (36-char UUID PK), `product_code` (16-char `PD` business code, unique per tenant), `product_name`, `product_category`, `product_price` (`DECIMAL(19,2)`, non-negative), `product_stock` (non-negative), `product_status` (DRAFT/ON_SALE/OFF_SALE), `product_remark`, plus standard audit columns and `deleted_flag`. RLS policy `pl_st_product_tenant` uses `current_setting('app.tenant_id', true)` for USING and WITH CHECK, matching V18.

3. **ProductPort carries the second cross-domain lookup.** `requireOnSaleProduct(productId)` returns the view when the product exists and is ON_SALE, otherwise `NOT_FOUND` / `PRODUCT_NOT_ON_SALE`. `OrderService` depends only on `com.xsframework.api.product.ProductPort` (never the module impl). The check is gated by `xs.product.order-validation-enabled` (default `true`) and only runs when `orderProductId` is non-blank, so all existing order/outbox callers — which omit the field — are unaffected. In an order-only assembly with no `ProductPort` bean the check is skipped.

4. **Lifecycle guards.** `on-sale` is legal from DRAFT or OFF_SALE; `off-sale` is legal only from ON_SALE; any other transition throws `PRODUCT_STATUS_CONFLICT`. `changePrice` and `create` reject negative prices (`PRODUCT_PRICE_INVALID`); `create` rejects negative stock (`PRODUCT_STOCK_INVALID`).

5. **Control-plane wiring.** Four permission points (`product:create`, `product:on-sale`, `product:off-sale`, `product:price`) added to `PermissionPointSeeder`. Four domain events (`PRODUCT_CREATED` / `ON_SALE` / `OFF_SALE` / `PRICE_CHANGED`) staged to the outbox in the caller's transaction and best-effort audit records — same discipline as order and customer.

6. **Order command shape.** `CreateOrderCommand` and the `CreateOrderRequest` record gain an optional `orderProductId` field. This is additive to the JSON contract and does not change persisted order columns (the order table keeps its existing `order_customer_id` free-text semantics).

## Consequences

- The `api-*` seam is now proven by a third independent business domain and a second cross-domain consumer inside order: order imports only `xs-api-product`, exactly as it imports `xs-api-customer` / `xs-api-audit` / `xs-api-outbox`.
- Bringing a product OFF_SALE immediately blocks new orders that reference it, with no order-side schema change.
- Legacy callers and order-only deployments that omit `orderProductId` keep the old behaviour; the default production posture is a real integrity check.
- New contracts: `docs/spec/openapi/product-api.yaml` and runtime `docs/api/openapi.yaml` gain 5 paths / 6 operations (plus the additive `orderProductId` on `createOrder`). G06 moves to `10 specs / 38 paths / 48 operations`.
- Test suite grows to **105 tests** (101 integration + 4 ArchUnit): 6 `ProductApiIntegrationTest` + 4 `OrderProductValidationIntegrationTest` cases.
- W03 (OWASP), W05 (Docker smoke), a real outbox broker and a PG19 environment remain open.
