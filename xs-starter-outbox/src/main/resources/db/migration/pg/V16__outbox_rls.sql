-- Transactional outbox PostgreSQL RLS (ADR 0003 / ADR 0012).
-- Tenant rows are isolated by app.tenant_id. The relay's discovery step is the only
-- cross-tenant read: it runs with no request tenant context, so TenantRlsDataSource
-- sets app.tenant_id to TenantIdResolver.SENTINEL ("__none__"). Only in that state may
-- a caller enumerate the distinct tenant ids that have due events. Every subsequent
-- read/write is executed inside TenantContext.call(tenantId, ...) and therefore matches
-- the tenant policy below, which is the W04 batch-job path.

ALTER TABLE st_outbox_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE st_outbox_event FORCE ROW LEVEL SECURITY;

CREATE POLICY pl_st_outbox_event_tenant ON st_outbox_event
  USING (tenant_id = current_setting('app.tenant_id', true))
  WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

CREATE POLICY pl_st_outbox_event_relay_discovery ON st_outbox_event
  FOR SELECT TO PUBLIC
  USING (current_setting('app.tenant_id', true) = '__none__');
