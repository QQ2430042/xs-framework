-- Order domain PostgreSQL RLS (ADR 0011). Mirrors V2/V4/V6/V8/V10/V12 conventions.

ALTER TABLE st_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_order FORCE ROW LEVEL SECURITY;
CREATE POLICY pl_st_order_tenant ON st_order
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE st_order_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_order_item FORCE ROW LEVEL SECURITY;
CREATE POLICY pl_st_order_item_tenant ON st_order_item
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
