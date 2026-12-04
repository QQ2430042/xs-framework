-- Product domain PostgreSQL RLS (ADR 0020). Mirrors V2/V4/V6/V8/V10/V12/V14/V16/V18 conventions.

ALTER TABLE st_product ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_product FORCE ROW LEVEL SECURITY;
CREATE POLICY pl_st_product_tenant ON st_product
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
