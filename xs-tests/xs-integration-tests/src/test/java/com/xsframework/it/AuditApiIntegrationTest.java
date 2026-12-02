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

@SpringBootTest(classes = MonolithApplication.class)
@AutoConfigureMockMvc
class AuditApiIntegrationTest {

    private static final String TENANT = "tenant-audit-1";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void recordQueryAndGetById() throws Exception {
        MvcResult recorded = mockMvc.perform(post("/api/v1/audit-events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + TENANT
                                + "\",\"actorId\":\"actor-1\",\"actorCode\":\"UC00000000000001\","
                                + "\"actorType\":\"USER\",\"actionCode\":\"ORDER_CREATED\","
                                + "\"targetType\":\"ORDER\",\"targetId\":\"ord-1\","
                                + "\"outcomeCode\":\"SUCCESS\",\"detailJson\":\"{\\\"amount\\\":42}\","
                                + "\"sourceIp\":\"127.0.0.1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.auditEventCode").exists())
                .andExpect(jsonPath("$.data.actionCode").value("ORDER_CREATED"))
                .andReturn();

        String eventId = JsonPath.read(recorded.getResponse().getContentAsString(), "$.data.auditEventId");

        mockMvc.perform(get("/api/v1/audit-events/{id}", eventId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.auditEventId").value(eventId));

        mockMvc.perform(get("/api/v1/audit-events")
                        .param("tenantId", TENANT)
                        .param("actionCode", "ORDER_CREATED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data[0].actionCode").value("ORDER_CREATED"));
    }

    @Test
    void businessOperationsEmitAuditEvents() throws Exception {
        String tenant = "tenant-audit-2";
        mockMvc.perform(post("/api/v1/users")
                        .header("X-Tenant-Id", tenant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"audited-user\",\"displayName\":\"Audited\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        mockMvc.perform(get("/api/v1/audit-events")
                        .param("tenantId", tenant)
                        .param("actionCode", "USER_CREATED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].actionCode").value("USER_CREATED"))
                .andExpect(jsonPath("$.data[0].actorType").value("SYSTEM"));
    }
}
