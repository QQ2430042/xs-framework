# ADR 0019: Customer business domain and cross-domain validation

- Status: Accepted
- Related: ADR 0003 (ports-and-adapters), ADR 0011 (first business domain / RLS template), ADR 0015 (claims-mode RBAC), ADR 0018 (PG RLS automation)
- Delivered as: FP1 (`xs-api-customer` / `xs-module-customer` / `xs-app-customer` + V17/V18 migrations), FP2 (monolith + standalone assembly, order cross-domain check, permission points, error codes), FP3 (integration tests), FP4 (contracts + gates + docs)

## Context

The framework had exactly one business slice (`order`, ADR 0011) to prove the reusable base. A second slice is needed to demonstrate that the `api-*` seam is genuinely reusable rather than order-specific, and that one business domain can consume another through a port without importing its implementation. The order table's `order_customer_id` was a free-text identifier with no referential meaning — an obvious candidate for a real customer master.

Two design points were confirmed with the user before coding:
1. A new customer is **ACTIVE** on creation (real master-data semantics); `activate` / `disable` flip status both ways.
2. Order placement **validates the customer** exists and is ACTIVE — proving a cross-domain `api-*` call — without changing the order table schema.

## Decision

1. **Three modules following the order template.** `xs-api-customer` (pure Java: `CustomerPort`, `CreateCustomerCommand`, `CustomerView`, `CustomerLevel`), `xs-module-customer` (`CustomerEntity` / `CustomerRepository` / `CustomerService` / `CustomerController`), `xs-app-customer` (standalone assembly on port 18089 with dev/H2, pg and prod profiles). Registered in root pom and BOM.

2. **Single tenant-private table `st_customer` (V17 common / V18 pg RLS).** Columns: `customer_id` (36-char UUID PK), `customer_code` (16-char `CU` business code, unique per tenant), `customer_name`, `customer_level` (NORMAL/VIP/SVIP), `customer_status` (ACTIVE/DISABLED), `customer_phone`, `customer_email`, `customer_remark`, plus the standard audit columns and `deleted_flag`. RLS policy `pl_st_customer_tenant` uses `current_setting('app.tenant_id', true)` for both USING and WITH CHECK, matching V14/V16.

3. **CustomerPort carries a cross-domain lookup.** `requireActiveCustomer(customerId)` returns the view when the customer exists and is ACTIVE, otherwise `NOT_FOUND` / `CUSTOMER_NOT_ACTIVE`. `OrderService` depends only on `com.xsframework.api.customer.CustomerPort` (never the module impl). The check is gated by `xs.customer.order-validation-enabled` (default `true`), injected through `@Value`. When disabled — or when the port bean is absent (an order-only assembly) — the check is skipped. This keeps legacy callers that post arbitrary customer identifiers working, while the default production behavior is a real integrity check.

4. **Opt-in switch, not a breaking default.** Existing order/outbox integration tests post `customer-001` and set `xs.customer.order-validation-enabled=false` explicitly. New tests in `OrderCustomerValidationIntegrationTest` set it to `true` and verify: ACTIVE customer orders pass, unknown customer → 404, DISABLED customer → 400.

5. **Control-plane wiring.** Four permission points (`customer:create`, `customer:activate`, `customer:disable`, `customer:level`) added to `PermissionPointSeeder`. Four domain events (`CUSTOMER_CREATED` / `ACTIVATED` / `DISABLED` / `LEVEL_CHANGED`) staged to the outbox in the caller's transaction and best-effort audit records — same discipline as order.

6. **Bean Validation failures are client errors.** While testing `createRejectsBlankName`, `@NotBlank` on the request record surfaced as HTTP 500 because `GlobalExceptionHandler` had no handler for `MethodArgumentNotValidException` / `ConstraintViolationException`. Added a handler mapping both to `400 VALIDATION_ERROR`. This is a genuine framework fix that benefits every `@Valid` endpoint, not just customer.

## Consequences

- The `api-*` seam is now proven by a second, independent business domain: order imports only `xs-api-customer` to validate a customer, exactly as it imports `xs-api-audit` / `xs-api-outbox`.
- A DISABLED customer can no longer place orders in assemblies that leave validation on — status changes take effect immediately across domains without a schema change on the order side.
- Order-only deployments (no `CustomerPort` bean) and legacy callers can opt out via the switch, so the change is backward compatible.
- New contracts: `docs/spec/openapi/customer-api.yaml` and runtime `docs/api/openapi.yaml` gain 5 paths / 6 operations. G06 moves to `9 specs / 33 paths / 42 operations`.
- Test suite grows to **95 tests** (91 integration + 4 ArchUnit): 6 `CustomerApiIntegrationTest` + 4 `OrderCustomerValidationIntegrationTest` cases.
- W03 (OWASP), W05 (Docker smoke), a real outbox broker and a PG19 environment remain open.
