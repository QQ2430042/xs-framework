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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "xs.auth.signing-keys=test-kid=c2VjcmV0LWZvci10ZXN0LW9ubHktMzItYnl0ZXM=",
                "xs.auth.bootstrap-kid=test-kid"
        }
)
@AutoConfigureMockMvc
class AuthApiIntegrationTest {

    private static final String TENANT = "tenant-1";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void loginRefreshReplayLogoutLifecycle() throws Exception {
        String userId = "11111111-1111-1111-1111-111111111111";

        mockMvc.perform(post("/api/v1/auth/credentials")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + userId
                                + "\",\"credentialUsername\":\"alice\",\"password\":\"p@ssw0rd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.authCredentialCode").exists());

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credentialUsername\":\"alice\",\"password\":\"p@ssw0rd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.accessToken").exists())
                .andExpect(jsonPath("$.data.signingKeyKid").value("test-kid"))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andReturn();

        String refreshToken = JsonPath.read(login.getResponse().getContentAsString(), "$.data.refreshToken");

        MvcResult refreshed = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.refreshToken").exists())
                .andReturn();

        // Replaying the rotated token revokes the whole family.
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));

        String newToken = JsonPath.read(refreshed.getResponse().getContentAsString(), "$.data.refreshToken");
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + newToken + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
    }

    @Test
    void loginWithWrongPasswordFails() throws Exception {
        String userId = "22222222-2222-2222-2222-222222222222";
        mockMvc.perform(post("/api/v1/auth/credentials")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + userId
                                + "\",\"credentialUsername\":\"bob\",\"password\":\"correct\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credentialUsername\":\"bob\",\"password\":\"wrong\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void refreshWithoutTenantFails() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"anything\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TENANT_REQUIRED"));
    }
}
