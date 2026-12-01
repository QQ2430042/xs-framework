-- Authorization domain PostgreSQL RLS (ADR 0010). Mirrors V2/V4/V6 conventions.
-- Tenant-owned tables get tenant_id policies; the global permission dictionary gets a console-role policy.

ALTER TABLE st_role ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_role FORCE ROW LEVEL SECURITY;
CREATE POLICY pl_st_role_tenant ON st_role
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE st_role_permission ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_role_permission FORCE ROW LEVEL SECURITY;
CREATE POLICY pl_st_role_permission_tenant ON st_role_permission
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE st_user_role ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_user_role FORCE ROW LEVEL SECURITY;
CREATE POLICY pl_st_user_role_tenant ON st_user_role
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

-- st_permission_point is control-plane global data; only the console role may read it.
ALTER TABLE st_permission_point ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_permission_point FORCE ROW LEVEL SECURITY;
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname = current_schema() AND tablename = 'st_permission_point' AND policyname = 'pl_st_permission_point_console') THEN
    CREATE POLICY pl_st_permission_point_console ON st_permission_point
      FOR ALL TO xs_console
      USING (true)
      WITH CHECK (true);
  END IF;
END
$$;
