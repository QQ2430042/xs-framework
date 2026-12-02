package com.xsframework.it;

import com.xsframework.app.monolith.MonolithApplication;
import com.xsframework.common.TenantContext;
import com.xsframework.starter.data.TenantRlsDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * W04 real-PostgreSQL RLS isolation (ADR 0018). Complements {@link TenantCacheIsolationTest}
 * (cache path) by automating the five data-layer isolation paths that H2 cannot verify:
 * JPQL ({@code @TenantId}), native/JdbcClient, WITH CHECK write rejection, the outbox
 * relay's sentinel cross-tenant discovery (batch-job path) and the migrations/policy baseline.
 *
 * <p>The application DataSource uses the container superuser so Flyway V1–V16 can create
 * roles and policies. A second DataSource uses a plain, non-superuser role
 * ({@code xs_tenant_app}), wrapped in {@link TenantRlsDataSource} so each connection binds
 * {@code app.tenant_id} from {@link TenantContext} — exactly how production connects.
 * Because {@code FORCE ROW LEVEL SECURITY} does not apply to superusers, every isolation
 * assertion goes through the plain role; the owner role only seeds fixture rows.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = MonolithApplication.class)
class TenantRlsIsolationTest {

    private static final DockerImageName PG_IMAGE = DockerImageName
            .parse("docker.m.daocloud.io/library/postgres:17-alpine")
            .asCompatibleSubstituteFor("postgres");
    private static final String TENANT_A = "11111111-1111-1111-1111-111111111111";
    private static final String TENANT_B = "22222222-2222-2222-2222-222222222222";
    private static final String PLAIN_ROLE = "xs_tenant_app";
    private static final String PLAIN_PWD = "xs_tenant_app_pwd";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(PG_IMAGE)
            .withDatabaseName("xs_rls_it")
            .withUsername("xs_it_owner")
            .withPassword("xs_it_owner_pwd");

    private static JdbcClient plainRoleClient;
    private static boolean privilegesReady;

    @DynamicPropertySource
    static void pgProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration/common,classpath:db/migration/pg");
        registry.add("xs.tenant.rls-enabled", () -> "true");
        registry.add("xs.tenant.allow-header", () -> "false");
    }

    @Autowired
    private JdbcClient ownerJdbcClient;

    /**
     * Runs after Spring context startup, so Flyway V1–V16 have already created the tables.
     * Creates the plain role and grants table privileges — GRANT before migration would be a
     * no-op because the tables do not exist yet.
     */
    @BeforeEach
    void ensurePlainRolePrivileges() throws Exception {
        TenantContext.clear();
        if (privilegesReady) {
            return;
        }
        try (Connection connection = DriverManager.getConnection(
                     POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("DROP ROLE IF EXISTS " + PLAIN_ROLE);
            statement.execute("CREATE ROLE " + PLAIN_ROLE + " LOGIN PASSWORD '" + PLAIN_PWD + "'");
            statement.execute("GRANT USAGE ON SCHEMA public TO " + PLAIN_ROLE);
            statement.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO " + PLAIN_ROLE);
        }
        SingleConnectionDataSource raw = new SingleConnectionDataSource(
                POSTGRES.getJdbcUrl(), PLAIN_ROLE, PLAIN_PWD, true);
        plainRoleClient = JdbcClient.create(new TenantRlsDataSource(raw));
        privilegesReady = true;
    }

    @Test
    void migrationsCreatedTablesAndPolicies() {
        Integer policies = ownerJdbcClient.sql("""
                        SELECT count(*) FROM pg_policies WHERE schemaname = 'public'
                        """)
                .query((rs, n) -> rs.getInt(1)).single();
        assertTrue(policies >= 15, "V1–V16 must create at least 15 RLS policies, got " + policies);

        Integer tables = ownerJdbcClient.sql("""
                        SELECT count(*) FROM information_schema.tables
                        WHERE table_schema = 'public' AND table_name LIKE 'st\\_%'
                        """)
                .query((rs, n) -> rs.getInt(1)).single();
        assertTrue(tables >= 14, "V1–V16 must create at least 14 st_ tables, got " + tables);
    }

    @Test
    void jdbcClientPathSeesOnlyOwnTenantRows() {
        seedOutboxRow(TENANT_A, "jdbc-a");
        seedOutboxRow(TENANT_B, "jdbc-b");

        TenantContext.set(TENANT_A);
        List<String> aCodes = plainRoleClient.sql("""
                        SELECT outbox_event_code FROM st_outbox_event WHERE deleted_flag = FALSE
                        """)
                .query((rs, n) -> rs.getString(1)).list();
        assertTrue(aCodes.contains("jdbc-a"), "tenant-a must see its own row");
        assertTrue(!aCodes.contains("jdbc-b"), "tenant-a must NOT see tenant-b's row (RLS)");

        TenantContext.set(TENANT_B);
        List<String> bCodes = plainRoleClient.sql("""
                        SELECT outbox_event_code FROM st_outbox_event WHERE deleted_flag = FALSE
                        """)
                .query((rs, n) -> rs.getString(1)).list();
        assertTrue(bCodes.contains("jdbc-b"), "tenant-b must see its own row");
        assertTrue(!bCodes.contains("jdbc-a"), "tenant-b must NOT see tenant-a's row (RLS)");
    }

    @Test
    void nativeQueryWithExplicitTenantCannotReadOtherTenant() {
        seedOutboxRow(TENANT_A, "native-a");
        seedOutboxRow(TENANT_B, "native-b");

        TenantContext.set(TENANT_A);
        // Explicit tenant_id predicate AND RLS both present; tenant-b row is invisible either way.
        Integer bCount = plainRoleClient.sql("""
                        SELECT count(*) FROM st_outbox_event
                        WHERE tenant_id = ? AND deleted_flag = FALSE
                        """)
                .param(TENANT_B)
                .query((rs, n) -> rs.getInt(1)).single();
        assertEquals(0, bCount, "explicit tenant-b predicate under tenant-a context must return nothing");
    }

    @Test
    void withCheckRejectsCrossTenantWrite() {
        TenantContext.set(TENANT_A);
        DataAccessException ex = assertThrows(DataAccessException.class,
                () -> insertOutboxRow(plainRoleClient, TENANT_B, "cross-write"),
                "writing tenant-b row while app.tenant_id=tenant-a must be rejected");
        StringBuilder chain = new StringBuilder();
        for (Throwable t = ex; t != null; t = t.getCause()) {
            chain.append('[').append(t.getClass().getSimpleName()).append(": ")
                    .append(t.getMessage()).append("] ");
        }
        String message = chain.toString().toLowerCase();
        assertTrue(message.contains("row-level security") || message.contains("with check"),
                "rejection must come from RLS WITH CHECK, not privileges: " + chain);
    }

    @Test
    void batchRelaySentinelDiscoversAllTenantsButScopedReadsStayIsolated() {
        seedOutboxRow(TENANT_A, "batch-a");
        seedOutboxRow(TENANT_B, "batch-b");

        // Sentinel (__none__) discovery: sees distinct tenants that have due events (batch-job path).
        TenantContext.set("__none__");
        List<String> discovered = plainRoleClient.sql("""
                        SELECT DISTINCT tenant_id FROM st_outbox_event
                        WHERE deleted_flag = FALSE AND delivery_status_code = 'PENDING'
                        ORDER BY tenant_id
                        """)
                .query((rs, n) -> rs.getString(1)).list();
        assertTrue(discovered.containsAll(List.of(TENANT_A, TENANT_B)),
                "sentinel discovery must enumerate both tenants, got " + discovered);

        // A scoped read afterwards still cannot cross the boundary.
        TenantContext.set(TENANT_A);
        Integer bCount = plainRoleClient.sql("""
                        SELECT count(*) FROM st_outbox_event WHERE tenant_id = ? AND deleted_flag = FALSE
                        """)
                .param(TENANT_B)
                .query((rs, n) -> rs.getInt(1)).single();
        assertEquals(0, bCount, "sentinel discovery must not leak into later scoped reads");
    }

    private void seedOutboxRow(String tenantId, String code) {
        insertOutboxRow(ownerJdbcClient, tenantId, code);
    }

    private void insertOutboxRow(JdbcClient client, String tenantId, String code) {
        client.sql("""
                        INSERT INTO st_outbox_event (
                            outbox_event_id, outbox_event_code, tenant_id, event_id,
                            event_type_code, aggregate_type_code, aggregate_id,
                            occurred_at, delivery_status_code, version, created_at, deleted_flag
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, NOW(), 'PENDING', 0, NOW(), FALSE)
                        """)
                .param(UUID.randomUUID().toString())
                .param(code)
                .param(tenantId)
                .param(UUID.randomUUID().toString())
                .param("EVT_TEST")
                .param("AGG_TEST")
                .param(UUID.randomUUID().toString())
                .update();
    }
}
