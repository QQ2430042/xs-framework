-- Auth domain PostgreSQL RLS (ADR 0007). Mirrors V2/V4 conventions.
-- Tenant-owned tables get tenant_id policies; the control-plane key table gets a console-role policy.

ALTER TABLE st_auth_credential ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_auth_credential FORCE ROW LEVEL SECURITY;
CREATE POLICY pl_st_auth_credential_tenant ON st_auth_credential
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE st_refresh_token ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_refresh_token FORCE ROW LEVEL SECURITY;
CREATE POLICY pl_st_refresh_token_tenant ON st_refresh_token
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

-- st_auth_key is control-plane global data; only the console role may read it.
ALTER TABLE st_auth_key ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_auth_key FORCE ROW LEVEL SECURITY;
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname = current_schema() AND tablename = 'st_auth_key' AND policyname = 'pl_st_auth_key_console') THEN
    CREATE POLICY pl_st_auth_key_console ON st_auth_key
      FOR ALL TO xs_console
      USING (true)
      WITH CHECK (true);
  END IF;
END
$$;
