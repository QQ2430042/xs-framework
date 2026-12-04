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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Production JWT mode: an order:create grant is required on the annotated create endpoint,
 * and a spoofed X-Tenant-Id cannot override the tenant taken from the verified JWT.
 */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_order_jwt;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "xs.customer.order-validation-enabled=false",
                "xs.tenant.allow-header=false",
                "xs.auth.signing-keys=ord-kid=c2VjcmV0LWZvci10ZXN0LW9ubHktMzItYnl0ZXM=",
                "xs.auth.bootstrap-kid=ord-kid"
        })
@AutoConfigureMockMvc
class OrderAuthorizationIntegrationTest {

    private static final String TENANT = "order-jwt-tenant";
    private static final String USER_ID = "cccccccc-cccc-cccc-cccc-cccccccccccc";
    private static final String ORDER_BODY =
            "{\"orderCustomerId\":\"customer-001\",\"orderItems\":["
                    + "{\"productName\":\"Desk\",\"itemQuantity\":1,\"itemUnitPrice\":12.00}]}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthzPort authzPort;

    @Test
    void jwtPrincipalNeedsOrderCreateGrant() throws Exception {
        mockMvc.perform(post("/api/v1/auth/credentials")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + USER_ID
                                + "\",\"credentialUsername\":\"orderuser\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk());

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credentialUsername\":\"orderuser\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String jwt = JsonPath.read(login.getResponse().getContentAsString(), "$.data.accessToken");

        // no grant yet: 403, and a spoofed tenant header does not help
        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + jwt)
                        .header("X-Tenant-Id", "spoofed-tenant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ORDER_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // seed the grant through the service layer (management endpoints are not header-trusted)
        PermissionPointView permission = TenantContext.call(TENANT, () ->
                authzPort.createPermissionPoint(new CreatePermissionPointCommand("order:create", "Create orders")));
        RoleView role = TenantContext.call(TENANT, () ->
                authzPort.createRole(new CreateRoleCommand("OrderCreators")));
        TenantContext.call(TENANT, () -> {
            authzPort.bindPermission(new BindPermissionCommand(role.roleId(), permission.permissionPointId()));
            authzPort.bindUserRole(new BindUserRoleCommand(USER_ID, role.roleId()));
            return null;
        });

        // with grant: succeeds, tenant comes from the JWT claim, not the spoofed header
        MvcResult created = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + jwt)
                        .header("X-Tenant-Id", "spoofed-tenant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ORDER_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.tenantId").value(TENANT))
                .andReturn();
        String orderId = JsonPath.read(created.getResponse().getContentAsString(), "$.data.orderId");

        // unannotated read endpoint needs no permission, but still needs a valid JWT
        mockMvc.perform(get("/api/v1/orders/" + orderId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderId").value(orderId));
    }
}
