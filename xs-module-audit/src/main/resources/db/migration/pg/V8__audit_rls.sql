-- Audit domain PostgreSQL RLS (ADR 0008).
-- st_audit_event is control-plane global data: only the console role may read it (cross-tenant audit).
ALTER TABLE st_audit_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_audit_event FORCE ROW LEVEL SECURITY;
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname = current_schema() AND tablename = 'st_audit_event' AND policyname = 'pl_st_audit_event_console') THEN
    CREATE POLICY pl_st_audit_event_console ON st_audit_event
      FOR ALL TO xs_console
      USING (true)
      WITH CHECK (true);
  END IF;
END
$$;
