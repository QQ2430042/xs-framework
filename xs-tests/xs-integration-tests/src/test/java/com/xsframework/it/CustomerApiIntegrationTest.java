package com.xsframework.it;

import com.jayway.jsonpath.JsonPath;
import com.xsframework.app.monolith.MonolithApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Customer domain (ADR 0019): create/list/get, lifecycle (activate/disable), level change,
 * tenant isolation and outbox events. Dev/header mode on a dedicated H2 database.
 */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_customer_api;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
        })
@AutoConfigureMockMvc
class CustomerApiIntegrationTest {

    private static final String TENANT = "customer-tenant";
    private static final String OTHER_TENANT = "customer-other-tenant";

    @Autowired
    private MockMvc mockMvc;

    private MvcResult createCustomer(String name, String level) throws Exception {
        return mockMvc.perform(post("/api/v1/customers")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerName\":\"" + name + "\",\"customerLevel\":\"" + level
                                + "\",\"customerPhone\":\"13800000000\","
                                + "\"customerEmail\":\"" + name + "@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customerStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.data.customerLevel").value(level))
                .andReturn();
    }

    @Test
    void createStartsActiveAndGetReturnsIt() throws Exception {
        String json = createCustomer("Acme", "VIP").getResponse().getContentAsString();
        String customerId = JsonPath.read(json, "$.data.customerId");
        String code = JsonPath.read(json, "$.data.customerCode");
        assertEquals("CU", code.substring(0, 2));

        mockMvc.perform(get("/api/v1/customers/" + customerId).header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customerId").value(customerId))
                .andExpect(jsonPath("$.data.customerName").value("Acme"))
                .andExpect(jsonPath("$.data.customerEmail").value("Acme@example.com"));
    }

    @Test
    void disableAndActivateFlipStatus() throws Exception {
        String json = createCustomer("Flip", "NORMAL").getResponse().getContentAsString();
        String customerId = JsonPath.read(json, "$.data.customerId");

        mockMvc.perform(post("/api/v1/customers/" + customerId + "/disable").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customerStatus").value("DISABLED"));

        mockMvc.perform(post("/api/v1/customers/" + customerId + "/activate").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customerStatus").value("ACTIVE"));
    }

    @Test
    void changeLevelRejectsUnknownTier() throws Exception {
        String json = createCustomer("Tiered", "NORMAL").getResponse().getContentAsString();
        String customerId = JsonPath.read(json, "$.data.customerId");

        mockMvc.perform(patch("/api/v1/customers/" + customerId + "/level")
                        .header("X-Tenant-Id", TENANT)
                        .param("customerLevel", "SVIP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customerLevel").value("SVIP"));

        mockMvc.perform(patch("/api/v1/customers/" + customerId + "/level")
                        .header("X-Tenant-Id", TENANT)
                        .param("customerLevel", "PLATINUM"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listAndTenantIsolation() throws Exception {
        String json = createCustomer("Isolated", "NORMAL").getResponse().getContentAsString();
        String customerId = JsonPath.read(json, "$.data.customerId");

        mockMvc.perform(get("/api/v1/customers").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(1)));
        mockMvc.perform(get("/api/v1/customers/" + customerId).header("X-Tenant-Id", OTHER_TENANT))
                .andExpect(status().isNotFound());
    }

    @Test
    void createRejectsBlankName() throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerName\":\"\",\"customerLevel\":\"NORMAL\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customerEventsAreStagedToOutbox() throws Exception {
        createCustomer("Eventful", "NORMAL");
        mockMvc.perform(get("/api/v1/outbox-events")
                        .header("X-Tenant-Id", TENANT)
                        .param("deliveryStatusCode", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data[?(@.eventTypeCode == 'CUSTOMER_CREATED')]").exists());
    }
}
