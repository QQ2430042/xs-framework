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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Dev/header mode: order lifecycle, amount rollup, state machine, audit events, tenant isolation. */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_order_api;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "xs.customer.order-validation-enabled=false"
        })
@AutoConfigureMockMvc
class OrderApiIntegrationTest {

    private static final String TENANT = "order-tenant";
    private static final String ORDER_ITEMS =
            "\"orderItems\":["
                    + "{\"productName\":\"Keyboard\",\"itemQuantity\":2,\"itemUnitPrice\":10.00},"
                    + "{\"productName\":\"Mouse\",\"itemQuantity\":3,\"itemUnitPrice\":5.50}]";

    @Autowired
    private MockMvc mockMvc;

    private MvcResult createOrder(String remark) throws Exception {
        return mockMvc.perform(post("/api/v1/orders")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderCustomerId\":\"customer-001\",\"orderRemark\":\"" + remark + "\","
                                + ORDER_ITEMS + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn();
    }

    @Test
    void createOrderRollsUpAmountsAndTransitions() throws Exception {
        String json = createOrder("first").getResponse().getContentAsString();

        assertEquals(36.5, ((Number) JsonPath.read(json, "$.data.orderTotalAmount")).doubleValue(), 0.001);
        assertEquals(2, ((Number) JsonPath.read(json, "$.data.orderItems.length()")).intValue());
        assertEquals(20.0, ((Number) JsonPath.read(json, "$.data.orderItems[0].itemLineAmount")).doubleValue(), 0.001);
        assertEquals(16.5, ((Number) JsonPath.read(json, "$.data.orderItems[1].itemLineAmount")).doubleValue(), 0.001);
        assertEquals("CREATED", JsonPath.read(json, "$.data.orderStatus"));
        assertEquals(TENANT, JsonPath.read(json, "$.data.tenantId"));
        assertTrue(((String) JsonPath.read(json, "$.data.orderCode")).startsWith("OD"));
        String orderId = JsonPath.read(json, "$.data.orderId");

        mockMvc.perform(get("/api/v1/orders/" + orderId).header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("CREATED"))
                .andExpect(jsonPath("$.data.orderItems.length()").value(2));

        mockMvc.perform(get("/api/v1/orders").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(1)));

        mockMvc.perform(post("/api/v1/orders/" + orderId + "/pay").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("PAID"));

        mockMvc.perform(post("/api/v1/orders/" + orderId + "/pay").header("X-Tenant-Id", TENANT))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));

        mockMvc.perform(post("/api/v1/orders/" + orderId + "/cancel").header("X-Tenant-Id", TENANT))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));

        String secondJson = createOrder("second").getResponse().getContentAsString();
        String secondId = JsonPath.read(secondJson, "$.data.orderId");
        mockMvc.perform(post("/api/v1/orders/" + secondId + "/cancel").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("CANCELLED"));
    }

    @Test
    void invalidItemsAndMissingOrderAreRejected() throws Exception {
        mockMvc.perform(post("/api/v1/orders")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderCustomerId\":\"customer-001\",\"orderItems\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ORDER_ITEMS_REQUIRED"));

        mockMvc.perform(post("/api/v1/orders")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderCustomerId\":\"customer-001\",\"orderItems\":["
                                + "{\"productName\":\"Bad\",\"itemQuantity\":0,\"itemUnitPrice\":1.00}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ORDER_ITEM_QUANTITY_INVALID"));

        mockMvc.perform(get("/api/v1/orders/does-not-exist").header("X-Tenant-Id", TENANT))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void auditEventsAreAppendedOnWrites() throws Exception {
        createOrder("audited");
        mockMvc.perform(get("/api/v1/audit-events")
                        .header("X-Tenant-Id", TENANT)
                        .param("actionCode", "ORDER_CREATED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data[0].actionCode").value("ORDER_CREATED"))
                .andExpect(jsonPath("$.data[0].targetType").value("ORDER"));
    }

    @Test
    void tenantIsolationOnOrders() throws Exception {
        String json = createOrder("isolated").getResponse().getContentAsString();
        String orderId = JsonPath.read(json, "$.data.orderId");
        mockMvc.perform(get("/api/v1/orders/" + orderId).header("X-Tenant-Id", "order-other-tenant"))
                .andExpect(status().isNotFound());
    }
}
