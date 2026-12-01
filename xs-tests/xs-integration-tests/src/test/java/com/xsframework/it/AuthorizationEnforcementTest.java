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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * deny-by-default enforcement: a verified JWT principal without the required grant gets
 * 403 on @RequirePermission endpoints; after a role grant it succeeds. Grants are seeded
 * via the service layer (management endpoints are not header-trusted in production).
 */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_authz_enforce;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "xs.tenant.allow-header=false",
                "xs.auth.signing-keys=enf-kid=c2VjcmV0LWZvci10ZXN0LW9ubHktMzItYnl0ZXM=",
                "xs.auth.bootstrap-kid=enf-kid"
        }
)
@AutoConfigureMockMvc
class AuthorizationEnforcementTest {

    private static final String TENANT = "enforce-tenant";
    private static final String USER_ID = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthzPort authzPort;

    @Test
    void requirePermissionIsDeniedThenAllowedAfterGrant() throws Exception {
        // bootstrap: create credential + login to obtain a signed JWT (sub = USER_ID)
        mockMvc.perform(post("/api/v1/auth/credentials")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + USER_ID
                                + "\",\"credentialUsername\":\"enforceuser\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk());

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credentialUsername\":\"enforceuser\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String jwt = JsonPath.read(login.getResponse().getContentAsString(), "$.data.accessToken");

        // no grant yet: annotated endpoint is denied with 403
        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"denied\",\"displayName\":\"Denied\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // seed the grant: user:create permission point -> role -> user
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

        // with grant: the same annotated endpoint now succeeds
        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"allowed\",\"displayName\":\"Allowed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.tenantId").value(TENANT));
    }
}
