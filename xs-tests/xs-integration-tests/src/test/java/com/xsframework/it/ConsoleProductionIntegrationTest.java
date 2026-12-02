package com.xsframework.it;

import com.jayway.jsonpath.JsonPath;
import com.xsframework.api.authz.AuthzPort;
import com.xsframework.api.authz.PermissionPointView;
import com.xsframework.app.console.ConsoleServiceApplication;
import com.xsframework.module.authz.PermissionPointSeeder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ADR 0014: the control-plane assembly must be usable under the production profile —
 * header trust disabled, permission dictionary seeded, and 401/403 responses still
 * carrying the request trace id (ADR 0013). Roles/bindings stay tenant-private and
 * are created through the JWT-protected authz management endpoints.
 */
@SpringBootTest(
        classes = ConsoleServiceApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_console_prod;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "xs.auth.signing-keys=prod16-kid=c2VjcmV0LWZvci10ZXN0LW9ubHktMzItYnl0ZXM=",
                "xs.auth.bootstrap-kid=prod16-kid",
                // The test classpath holds several assemblies' application*.yml files with
                // the same names. Pin the two security switches explicitly; a real console
                // boot jar contains only its own config and needs no override.
                "xs.tenant.allow-header=false",
                "xs.authz.seed-permissions=true"
        }
)
@ActiveProfiles("prod")
@AutoConfigureMockMvc
class ConsoleProductionIntegrationTest {

    private static final String TENANT = "prod-tenant";
    private static final String USER_ID = "cccccccc-cccc-cccc-cccc-cccccccccccc";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthzPort authzPort;

    @Autowired
    private PermissionPointSeeder seeder;

    @Test
    void permissionDictionaryIsSeededAndIdempotent() {
        List<String> keys = authzPort.listPermissionPoints().stream()
                .map(PermissionPointView::permissionKey).toList();
        for (String key : PermissionPointSeeder.PERMISSION_KEYS) {
            assertTrue(keys.contains(key), "missing seeded permission key: " + key);
        }
        int before = authzPort.listPermissionPoints().size();
        seeder.run(new DefaultApplicationArguments());
        assertEquals(before, authzPort.listPermissionPoints().size(), "seeding must be idempotent");
    }

    @Test
    void missingBearerTokenReturns401WithTraceId() throws Exception {
        mockMvc.perform(get("/api/v1/outbox-events").header("X-Trace-Id", "trace-401"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"))
                .andExpect(jsonPath("$.traceId").value("trace-401"))
                .andExpect(header().string("X-Trace-Id", "trace-401"));
    }

    @Test
    void denyByDefaultThenGrantAllowsWithTraceId() throws Exception {
        String jwt = login();

        // Verified principal without a grant: deny-by-default (ADR 0010).
        mockMvc.perform(get("/api/v1/outbox-events")
                        .header("Authorization", "Bearer " + jwt)
                        .header("X-Trace-Id", "trace-403"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.traceId").value("trace-403"))
                .andExpect(header().string("X-Trace-Id", "trace-403"));

        String permissionPointId = findPermissionPointId("outbox:read");
        String roleId = createRole(jwt, "Outbox Readers");
        bindPermission(jwt, roleId, permissionPointId);
        bindUserRole(jwt, roleId);

        mockMvc.perform(get("/api/v1/outbox-events")
                        .header("Authorization", "Bearer " + jwt)
                        .header("X-Trace-Id", "trace-200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.traceId").value("trace-200"))
                .andExpect(header().string("X-Trace-Id", "trace-200"));
    }

    private String login() throws Exception {
        mockMvc.perform(post("/api/v1/auth/credentials")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + USER_ID
                                + "\",\"credentialUsername\":\"produser\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk());
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credentialUsername\":\"produser\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.data.accessToken");
    }

    private String findPermissionPointId(String key) {
        return authzPort.listPermissionPoints().stream()
                .filter(p -> key.equals(p.permissionKey()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("seeded permission not found: " + key))
                .permissionPointId();
    }

    private String createRole(String jwt, String roleName) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/authz/roles")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleName\":\"" + roleName + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.data.roleId");
    }

    private void bindPermission(String jwt, String roleId, String permissionPointId) throws Exception {
        mockMvc.perform(post("/api/v1/authz/role-permissions")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleId\":\"" + roleId + "\",\"permissionPointId\":\""
                                + permissionPointId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
    }

    private void bindUserRole(String jwt, String roleId) throws Exception {
        mockMvc.perform(post("/api/v1/authz/user-roles")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + USER_ID + "\",\"roleId\":\"" + roleId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
    }
}
