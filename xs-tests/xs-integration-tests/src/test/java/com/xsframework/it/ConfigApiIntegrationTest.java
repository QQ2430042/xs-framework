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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = MonolithApplication.class)
@AutoConfigureMockMvc
class ConfigApiIntegrationTest {

    private static final String TENANT = "tenant-config-1";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void upsertResolveListDisableLifecycle() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/config-items")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configKey\":\"max-orders\",\"configValue\":\"100\",\"configType\":\"INT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.configItemCode").exists())
                .andExpect(jsonPath("$.data.configStatus").value("ACTIVE"))
                .andReturn();

        String itemId = JsonPath.read(created.getResponse().getContentAsString(), "$.data.configItemId");

        mockMvc.perform(get("/api/v1/config-items/resolve")
                        .header("X-Tenant-Id", TENANT)
                        .param("configKey", "max-orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.configValue").value("100"));

        mockMvc.perform(get("/api/v1/config-items")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].configKey").value("max-orders"));

        // Upsert with the same key updates the existing row, no duplicate.
        mockMvc.perform(post("/api/v1/config-items")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configKey\":\"max-orders\",\"configValue\":\"200\",\"configType\":\"INT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.configValue").value("200"));

        mockMvc.perform(patch("/api/v1/config-items/{id}/disable", itemId)
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        mockMvc.perform(get("/api/v1/config-items/resolve")
                        .header("X-Tenant-Id", TENANT)
                        .param("configKey", "max-orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value((Object) null));
    }

    @Test
    void resolveWithoutTenantFails() throws Exception {
        mockMvc.perform(get("/api/v1/config-items/resolve").param("configKey", "anything"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TENANT_REQUIRED"));
    }
}
