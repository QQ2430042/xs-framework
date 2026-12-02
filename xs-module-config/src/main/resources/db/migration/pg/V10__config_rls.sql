-- Config domain PostgreSQL RLS (ADR 0008). Tenant-private table, mirrors V2 user RLS.
ALTER TABLE st_config_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_config_item FORCE ROW LEVEL SECURITY;
CREATE POLICY pl_st_config_item_tenant ON st_config_item
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
