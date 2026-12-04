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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cross-domain validation (ADR 0020): with xs.product.order-validation-enabled=true, order
 * placement resolves an optional orderProductId through ProductPort (api-* only) and rejects an
 * unknown or non-ON_SALE product, while an ON_SALE product is accepted. The customer check stays
 * on, so each case first registers an ACTIVE customer.
 */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_order_product;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "xs.product.order-validation-enabled=true"
        })
@AutoConfigureMockMvc
class OrderProductValidationIntegrationTest {

    private static final String TENANT = "order-product-tenant";

    private static final String ORDER_ITEMS =
            "\"orderItems\":[{\"productName\":\"Desk\",\"itemQuantity\":1,\"itemUnitPrice\":100.00}]";

    @Autowired
    private MockMvc mockMvc;

    private String createActiveCustomer(String name) throws Exception {
        String json = mockMvc.perform(post("/api/v1/customers")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerName\":\"" + name + "\",\"customerLevel\":\"NORMAL\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.data.customerId");
    }

    private String createProduct(String name, boolean onSale) throws Exception {
        String json = mockMvc.perform(post("/api/v1/products")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productName\":\"" + name + "\",\"productPrice\":100.00,"
                                + "\"productStock\":5}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String productId = JsonPath.read(json, "$.data.productId");
        if (onSale) {
            mockMvc.perform(post("/api/v1/products/" + productId + "/on-sale")
                            .header("X-Tenant-Id", TENANT))
                    .andExpect(status().isOk());
        }
        return productId;
    }

    private MvcResult placeOrder(String customerId, String productId) throws Exception {
        return mockMvc.perform(post("/api/v1/orders")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderCustomerId\":\"" + customerId + "\","
                                + "\"orderProductId\":\"" + productId + "\","
                                + ORDER_ITEMS + "}"))
                .andReturn();
    }

    @Test
    void onSaleProductCanPlaceOrder() throws Exception {
        String customerId = createActiveCustomer("GoodCustomer");
        String productId = createProduct("OnSaleProduct", true);
        MvcResult result = placeOrder(customerId, productId);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    @Test
    void unknownProductIsRejected() throws Exception {
        String customerId = createActiveCustomer("UnknownProductCustomer");
        MvcResult result = placeOrder(customerId, "00000000-0000-0000-0000-000000000000");
        assertEquals(404, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    @Test
    void draftProductIsRejected() throws Exception {
        String customerId = createActiveCustomer("DraftProductCustomer");
        String productId = createProduct("DraftProduct", false);
        MvcResult result = placeOrder(customerId, productId);
        assertEquals(400, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    @Test
    void productVisibleAcrossTenantsIsolation() throws Exception {
        String customerId = createActiveCustomer("IsolationCustomer");
        String productId = createProduct("IsolatedProduct", true);
        MvcResult result = mockMvc.perform(post("/api/v1/orders")
                        .header("X-Tenant-Id", "order-product-other")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderCustomerId\":\"" + customerId + "\","
                                + "\"orderProductId\":\"" + productId + "\","
                                + ORDER_ITEMS + "}"))
                .andReturn();
        // The tenant-mismatched customer resolves first (404) — either domain denies cross-tenant access.
        assertEquals(404, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        mockMvc.perform(get("/api/v1/products/" + productId)
                        .header("X-Tenant-Id", "order-product-other"))
                .andExpect(status().isNotFound());
    }
}
