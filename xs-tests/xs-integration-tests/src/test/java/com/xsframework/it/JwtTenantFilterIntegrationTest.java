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

/**
 * Production-mode tenant context: header trust disabled, JWT verification enabled (ADR 0009).
 * Bootstraps identity through the header-trusted auth endpoints, then proves business
 * endpoints derive TenantContext solely from the verified JWT claim.
 */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                // isolated H2 database: avoid sharing the ACTIVE signing key with other test contexts
                "spring.datasource.url=jdbc:h2:mem:xs_jwt_filter;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "xs.tenant.allow-header=false",
                "xs.auth.signing-keys=prod-kid=c2VjcmV0LWZvci10ZXN0LW9ubHktMzItYnl0ZXM=",
                "xs.auth.bootstrap-kid=prod-kid"
        }
)
@AutoConfigureMockMvc
class JwtTenantFilterIntegrationTest {

    private static final String TENANT = "jwt-tenant";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void businessEndpointWithoutJwtIsRejectedWith401() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nojwt\",\"displayName\":\"No JWT\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void malformedJwtIsRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/v1/users/00000000-0000-0000-0000-000000000000")
                        .header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void validJwtEstablishesTenantContextAndOverridesHeader() throws Exception {
        String userId = "77777777-7777-7777-7777-777777777777";

        // 1) bootstrap: create credential via header-trusted endpoint
        mockMvc.perform(post("/api/v1/auth/credentials")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + userId
                                + "\",\"credentialUsername\":\"jwtuser\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        // 2) bootstrap: login via header-trusted endpoint, obtain signed JWT
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credentialUsername\":\"jwtuser\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn();
        String accessToken = JsonPath.read(login.getResponse().getContentAsString(), "$.data.accessToken");

        // 3) business endpoint with JWT only (no header): tenant context from tid claim
        //    (config-items is unannotated; authorization is tested separately)
        mockMvc.perform(post("/api/v1/config-items")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configKey\":\"jwt-key\",\"configValue\":\"v\",\"configType\":\"STRING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.tenantId").value(TENANT));

        // 4) spoofed header must NOT override the verified JWT claim
        mockMvc.perform(post("/api/v1/config-items")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("X-Tenant-Id", "evil-tenant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configKey\":\"spoof-key\",\"configValue\":\"v\",\"configType\":\"STRING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.tenantId").value(TENANT));
    }

    @Test
    void bootstrapLoginNeedsNoJwt() throws Exception {
        String userId = "88888888-8888-8888-8888-888888888888";
        mockMvc.perform(post("/api/v1/auth/credentials")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + userId
                                + "\",\"credentialUsername\":\"bootstrap\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credentialUsername\":\"bootstrap\",\"password\":\"p@ss\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.accessToken").exists());
    }
}
