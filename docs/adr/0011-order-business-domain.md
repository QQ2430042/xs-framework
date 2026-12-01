# ADR 0011: First business domain (order)

- Status: Accepted
- Related: VISION (data plane / order of work), ADR 0005 (console vs business modules), ADR 0006 (caliber 5: first business domain = order), ADR 0007 (auth/JWT), ADR 0008 (audit/config), ADR 0009 (JWT verification filter), ADR 0010 (RBAC)

## Context

All control-plane domains (`tenant`, `user`, `auth`, `authorization`, `audit`, `config`) and the production JWT verification filter were done. The VISION explicitly reserves step 2 for one real business domain end to end, to prove the base is reusable rather than console-specific. Until now every module was a console domain owned by the same team; a data-plane domain had never exercised the `api-* / module-* / app-*` template with real business data, a two-table transaction, and cross-cutting control-plane ports.

## Decision

1. **Scope — two tenant-private tables (not one, not three).**
   - `st_order` (`BaseEntity`, Flyway V13): header with `order_code`, `order_customer_id`, `order_total_amount`, `order_status`, `order_remark`.
   - `st_order_item` (`BaseEntity`, V13): lines with `order_item_code`, `order_id`, `product_name` (snapshot), `item_quantity`, `item_unit_price`, `item_line_amount`.
   - Both carry `@TenantId` + PG RLS (V14). No `st_order_status_log`: append-only status history is deferred, keeping the first domain minimal. A single header table was rejected because it would not prove the transaction/association capability of the base.
   - Product is referenced by snapshot name only — there is no product domain yet, and cross-domain joins are forbidden by VISION rule 4.

2. **Amount rollup in one transaction.** `item_line_amount = item_unit_price * item_quantity` (scale 2, HALF_UP); `order_total_amount` is the sum of all line amounts. Header and lines are written in one `@Transactional` method, so a failure on any line rolls back the header. Input validation (non-empty items, positive quantity, non-negative price, non-blank customer/product name) rejects bad requests with explicit `ORDER_*` error codes before any write.

3. **Minimal state machine.** `CREATED -> PAID` via `POST /api/v1/orders/{orderId}/pay`, `CREATED -> CANCELLED` via `/cancel`. Only a `CREATED` order may transition; any other status returns `ORDER_STATUS_CONFLICT` (HTTP 400). No reverse transitions.

4. **Full cross-cutting chain (the point of this domain).**
   - `createOrder` / `payOrder` / `cancelOrder` carry `@RequirePermission("order:create" / "order:pay" / "order:cancel")`. In production JWT mode the `AuthorizationInterceptor` (ADR 0010) denies with 403 unless the verified principal holds the grant.
   - `getOrder` / `listOrders` are deliberately unannotated, keeping them usable as read-only probes and preserving the existing unannotated-endpoint contract.
   - Write operations emit `AuditPort` events (`ORDER_CREATED` / `ORDER_PAID` / `ORDER_CANCELLED`) through `ObjectProvider<AuditPort>`, best-effort and non-fatal, exactly like `UserService` (ADR 0008).
   - The module depends only on `xs-api-order`, `xs-api-authz`, `xs-api-audit`, `xs-common-core` and the two starters. It never imports a console module implementation, satisfying VISION rule 2 and the ArchUnit slice rule.

5. **Dual assembly.** Wired into `xs-app-monolith` and shipped as `xs-app-order` (port 18087) with its own H2/PG profiles and Dockerfile. The standalone service is dev header mode: it does not assemble `xs-module-auth` (so no `JwtTenantFilter`) or `xs-module-authz` (so no `AuthorizationInterceptor`), and `AuditPort` has no bean (so the optional instrumentation is skipped). Full enforcement is a monolith production-profile capability; migrating standalone services to JWT is step 3 of VISION and explicitly out of scope here.

6. **Naming caliber.** Compound column names only; `<domain>_id` 36-char UUID PK, `<domain>_code` 16-char business code (`OD` / `OI` prefixes), snake_case, version + soft-delete/hard-delete audit columns.

## Consequences

- The framework now has a data-plane domain built from the same template as the console domains; "assembly decision, not a rewrite" is demonstrated by two working assemblies of the same `xs-module-order` jar.
- N+1 queries in `list()` (one item query per order) are acceptable at this scale; a batch fetch can be introduced with a real product/query load, without changing the port.
- `product_name` is a snapshot and will not follow product renames; a future product domain should store `product_id` and resolve through a port.
- Standalone `xs-app-order` cannot enforce authorization or emit audit events until remote adapters / JWT migration land (VISION step 3). This is documented rather than hidden.
- Three new `@RequirePermission` keys need seeding before the annotated endpoints are reachable in production, consistent with ADR 0010's bootstrap caveat. Tests seed grants via the service layer.
