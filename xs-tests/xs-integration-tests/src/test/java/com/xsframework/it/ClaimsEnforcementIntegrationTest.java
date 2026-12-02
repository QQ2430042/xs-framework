package com.xsframework.it;

import com.jayway.jsonpath.JsonPath;
import com.xsframework.api.authz.AuthzPort;
import com.xsframework.api.authz.BindPermissionCommand;
import com.xsframework.api.authz.BindUserRoleCommand;
import com.xsframework.api.authz.CreatePermissionPointCommand;
import com.xsframework.api.authz.CreateRoleCommand;
import com.xsframework.api.authz.PermissionPointView;
import com.xsframework.api.authz.RoleView;
import com.xsframework.app.monolith.MonolithApplication;
import com.xsframework.common.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ADR 0015 — {@code xs.authz.enforcement=claims} mode: the interceptor decides from the
 * self-contained permission snapshot in the JWT, never querying the local authz store.
 *
 * <p>Contrast with {@link AuthorizationEnforcementTest}: in {@code local} mode the SAME
 * token turns from 403 to 200 after a grant (real-time lookup). Here the SAME token stays
 * 403 — a grant only takes effect on the next login/refresh, which re-issues the snapshot.
 * This is the semantic required for a standalone business service whose database has no
 * role/permission bindings.</p>
 */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_claims_enforce;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "xs.tenant.allow-header=false",
                "xs.auth.signing-keys=claims-kid=c2VjcmV0LWZvci10ZXN0LW9ubHktMzItYnl0ZXM=",
                "xs.auth.bootstrap-kid=claims-kid",
                "xs.authz.enforcement=claims"
        }
)
@AutoConfigureMockMvc
class ClaimsEnforcementIntegrationTest {

    private static final String TENANT = "claims-tenant";
    private static final String USER_ID = "dddddddd-dddd-dddd-dddd-dddddddddddd";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthzPort authzPort;

    @Test
    void snapshotDeniesUntilTokenIsReissued() throws Exception {
        bootstrapCredential();
        String firstJwt = login();

        // 1) token issued with no grants -> empty snapshot -> 403 on an annotated endpoint
        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + firstJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"before\",\"displayName\":\"Before\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // 2) seed a real grant in the local store
        grantUserCreate();

        // 3) SAME token still 403 — claims mode must not consult the local authz store
        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + firstJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"stale\",\"displayName\":\"Stale\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // 4) re-login embeds the refreshed snapshot -> 200
        String refreshedJwt = login();
        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + refreshedJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"after\",\"displayName\":\"After\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.tenantId").value(TENANT));
    }

    private void bootstrapCredential() throws Exception {
        mockMvc.perform(post("/api/v1/auth/credentials")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + USER_ID
                                + "\",\"credentialUsername\":\"claimsuser\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk());
    }

    private String login() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credentialUsername\":\"claimsuser\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.data.accessToken");
    }

    private void grantUserCreate() {
        PermissionPointView permission = TenantContext.call(TENANT,
                () -> authzPort.createPermissionPoint(
                        new CreatePermissionPointCommand("user:create", "Create users")));
        RoleView role = TenantContext.call(TENANT,
                () -> authzPort.createRole(new CreateRoleCommand("Creators")));
        String roleId = role.roleId();
        TenantContext.call(TENANT, () -> {
            authzPort.bindPermission(new BindPermissionCommand(roleId, permission.permissionPointId()));
            authzPort.bindUserRole(new BindUserRoleCommand(USER_ID, roleId));
            return null;
        });
    }
}
