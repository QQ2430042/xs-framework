-- Customer domain PostgreSQL RLS (ADR 0019). Mirrors V2/V4/V6/V8/V10/V12/V14/V16 conventions.

ALTER TABLE st_customer ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_customer FORCE ROW LEVEL SECURITY;
CREATE POLICY pl_st_customer_tenant ON st_customer
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
