package com.xsframework.it;

import com.jayway.jsonpath.JsonPath;
import com.xsframework.app.monolith.MonolithApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Dev/header mode: authorization management API CRUD. */
@SpringBootTest(classes = MonolithApplication.class)
@AutoConfigureMockMvc
class AuthzApiIntegrationTest {

    private static final String TENANT = "authz-tenant";
    private static final String USER_ID = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void permissionRoleBindingsLifecycle() throws Exception {
        // create permission point
        MvcResult pp = mockMvc.perform(post("/api/v1/authz/permission-points")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissionKey\":\"user:create\",\"permissionDesc\":\"Create users\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.permissionKey").value("user:create"))
                .andReturn();
        String permissionPointId = JsonPath.read(pp.getResponse().getContentAsString(), "$.data.permissionPointId");

        // duplicate permission key rejected
        mockMvc.perform(post("/api/v1/authz/permission-points")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissionKey\":\"user:create\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERMISSION_KEY_EXISTS"));

        // create role
        MvcResult role = mockMvc.perform(post("/api/v1/authz/roles")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleName\":\"Editor\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.tenantId").value(TENANT))
                .andReturn();
        String roleId = JsonPath.read(role.getResponse().getContentAsString(), "$.data.roleId");

        // bind permission to role
        mockMvc.perform(post("/api/v1/authz/role-permissions")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleId\":\"" + roleId + "\",\"permissionPointId\":\"" + permissionPointId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.roleId").value(roleId));

        // bind user to role
        mockMvc.perform(post("/api/v1/authz/user-roles")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + USER_ID + "\",\"roleId\":\"" + roleId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.userId").value(USER_ID));

        // list bindings
        mockMvc.perform(get("/api/v1/authz/user-roles")
                        .header("X-Tenant-Id", TENANT)
                        .param("userId", USER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].userId").value(USER_ID));

        mockMvc.perform(get("/api/v1/authz/permission-points")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void managementEndpointsRequireTenant() throws Exception {
        mockMvc.perform(post("/api/v1/authz/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleName\":\"NoTenant\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TENANT_REQUIRED"));
    }
}
