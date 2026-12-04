package com.xsframework.module.authz;

import com.xsframework.common.Ids;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Idempotently seeds the global permission-point dictionary (ADR 0014).
 *
 * <p>{@code st_permission_point} is control-plane data protected by a PostgreSQL RLS
 * policy that only the {@code xs_console} role may write (V12). The application login
 * therefore switches to that role inside one transaction with
 * {@code SET LOCAL ROLE xs_console}; on H2 there is no RLS so the same INSERT runs
 * directly. Failure is deliberately non-fatal: a missing role grant on PostgreSQL
 * produces a warning instead of blocking startup, and the operator can seed through
 * the authz service layer instead.</p>
 *
 * <p>Only the global dictionary is seeded here. Roles and bindings stay tenant-private
 * and must be created through the {@code /api/v1/authz} endpoints with a verified JWT.</p>
 */
@Component
@ConditionalOnProperty(prefix = "xs.authz", name = "seed-permissions", havingValue = "true")
public class PermissionPointSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PermissionPointSeeder.class);

    /** Mirrors every {@code @RequirePermission} key currently present in the codebase. */
    public static final List<String> PERMISSION_KEYS = List.of(
            "user:create",
            "order:create", "order:pay", "order:cancel",
            "customer:create", "customer:activate", "customer:disable", "customer:level",
            "product:create", "product:on-sale", "product:off-sale", "product:price",
            "outbox:read", "outbox:dispatch", "outbox:retry"
    );

    private final JdbcTemplate jdbc;
    private final DataSource dataSource;
    private final TransactionTemplate transaction;

    public PermissionPointSeeder(JdbcTemplate jdbc, DataSource dataSource,
                                 PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean postgres = isPostgreSQL();
        try {
            Integer inserted = transaction.execute(status -> {
                if (postgres) {
                    jdbc.execute("SET LOCAL ROLE xs_console");
                }
                int count = 0;
                for (String key : PERMISSION_KEYS) {
                    count += jdbc.update(
                            "INSERT INTO st_permission_point ("
                                    + "permission_point_id, permission_point_code, permission_key, "
                                    + "permission_desc, permission_status, version, created_by, created_at, deleted_flag) "
                                    + "SELECT ?, ?, ?, ?, 'ACTIVE', 0, ?, ?, FALSE "
                                    + "WHERE NOT EXISTS (SELECT 1 FROM st_permission_point WHERE permission_key = ?)",
                            Ids.uuid(), Ids.businessCode("PP"), key, "Seeded: " + key,
                            "SYSTEM", Timestamp.from(Instant.now()), key);
                }
                return count;
            });
            log.info("Permission point seeding complete: inserted={} declaredKeys={} postgresRoleSwitch={}",
                    inserted, PERMISSION_KEYS.size(), postgres);
        } catch (RuntimeException ex) {
            log.warn("Permission point seeding skipped ({}). On PostgreSQL grant xs_console "
                    + "to the application login before enabling seed-permissions.", ex.getMessage());
        }
    }

    private boolean isPostgreSQL() {
        try (Connection connection = dataSource.getConnection()) {
            String product = connection.getMetaData().getDatabaseProductName();
            return product != null && product.toLowerCase(Locale.ROOT).contains("postgresql");
        } catch (SQLException ex) {
            return false;
        }
    }
}
