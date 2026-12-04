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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cross-domain validation (ADR 0019): with xs.customer.order-validation-enabled=true, order
 * placement resolves the customer through CustomerPort (api-* only) and rejects an unknown or
 * DISABLED customer, while an ACTIVE customer is accepted.
 */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_order_customer;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "xs.customer.order-validation-enabled=true"
        })
@AutoConfigureMockMvc
class OrderCustomerValidationIntegrationTest {

    private static final String TENANT = "order-customer-tenant";

    private static final String ORDER_ITEMS =
            "\"orderItems\":[{\"productName\":\"Desk\",\"itemQuantity\":1,\"itemUnitPrice\":100.00}]";

    @Autowired
    private MockMvc mockMvc;

    private String createCustomer(String name) throws Exception {
        String json = mockMvc.perform(post("/api/v1/customers")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerName\":\"" + name + "\",\"customerLevel\":\"NORMAL\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.data.customerId");
    }

    private MvcResult placeOrder(String customerId) throws Exception {
        return mockMvc.perform(post("/api/v1/orders")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderCustomerId\":\"" + customerId + "\","
                                + ORDER_ITEMS + "}"))
                .andReturn();
    }

    @Test
    void activeCustomerCanPlaceOrder() throws Exception {
        String customerId = createCustomer("GoodCustomer");
        MvcResult result = placeOrder(customerId);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        String json = result.getResponse().getContentAsString();
        assertEquals(customerId, JsonPath.read(json, "$.data.orderCustomerId"));
    }

    @Test
    void unknownCustomerIsRejected() throws Exception {
        MvcResult result = placeOrder("00000000-0000-0000-0000-000000000000");
        assertEquals(404, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    @Test
    void disabledCustomerIsRejected() throws Exception {
        String customerId = createCustomer("BadCustomer");
        mockMvc.perform(post("/api/v1/customers/" + customerId + "/disable")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk());
        MvcResult result = placeOrder(customerId);
        assertEquals(400, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    @Test
    void customerVisibleAcrossTenantsIsolation() throws Exception {
        String customerId = createCustomer("IsolatedCustomer");
        mockMvc.perform(get("/api/v1/customers/" + customerId)
                        .header("X-Tenant-Id", "order-customer-other"))
                .andExpect(status().isNotFound());
    }
}
