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
 * Product domain (ADR 0020): create/list/get, lifecycle (on-sale/off-sale), price change,
 * tenant isolation and outbox events. Dev/header mode on a dedicated H2 database.
 */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_product_api;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
        })
@AutoConfigureMockMvc
class ProductApiIntegrationTest {

    private static final String TENANT = "product-tenant";
    private static final String OTHER_TENANT = "product-other-tenant";

    @Autowired
    private MockMvc mockMvc;

    private MvcResult createProduct(String name, String price) throws Exception {
        return mockMvc.perform(post("/api/v1/products")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productName\":\"" + name + "\",\"productCategory\":\"ELECTRONICS\","
                                + "\"productPrice\":" + price + ",\"productStock\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productStatus").value("DRAFT"))
                .andExpect(jsonPath("$.data.productPrice").value(Double.parseDouble(price)))
                .andReturn();
    }

    @Test
    void createStartsDraftAndGetReturnsIt() throws Exception {
        String json = createProduct("Laptop", "199.99").getResponse().getContentAsString();
        String productId = JsonPath.read(json, "$.data.productId");
        String code = JsonPath.read(json, "$.data.productCode");
        assertEquals("PD", code.substring(0, 2));

        mockMvc.perform(get("/api/v1/products/" + productId).header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productId").value(productId))
                .andExpect(jsonPath("$.data.productName").value("Laptop"))
                .andExpect(jsonPath("$.data.productCategory").value("ELECTRONICS"));
    }

    @Test
    void onSaleAndOffSaleFlipStatus() throws Exception {
        String json = createProduct("Mouse", "25.00").getResponse().getContentAsString();
        String productId = JsonPath.read(json, "$.data.productId");

        mockMvc.perform(post("/api/v1/products/" + productId + "/on-sale").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productStatus").value("ON_SALE"));

        mockMvc.perform(post("/api/v1/products/" + productId + "/off-sale").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productStatus").value("OFF_SALE"));

        // OFF_SALE -> ON_SALE is allowed; ON_SALE -> ON_SALE is a conflict.
        mockMvc.perform(post("/api/v1/products/" + productId + "/on-sale").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productStatus").value("ON_SALE"));
        mockMvc.perform(post("/api/v1/products/" + productId + "/on-sale").header("X-Tenant-Id", TENANT))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changePriceRejectsNegativePrice() throws Exception {
        String json = createProduct("Keyboard", "99.00").getResponse().getContentAsString();
        String productId = JsonPath.read(json, "$.data.productId");

        mockMvc.perform(patch("/api/v1/products/" + productId + "/price")
                        .header("X-Tenant-Id", TENANT)
                        .param("productPrice", "79.50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productPrice").value(79.50));

        mockMvc.perform(patch("/api/v1/products/" + productId + "/price")
                        .header("X-Tenant-Id", TENANT)
                        .param("productPrice", "-1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createRejectsNegativeStockAndBlankName() throws Exception {
        mockMvc.perform(post("/api/v1/products")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productName\":\"Bad\",\"productPrice\":10,\"productStock\":-5}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/products")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productName\":\"\",\"productPrice\":10,\"productStock\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listAndTenantIsolation() throws Exception {
        String json = createProduct("Isolated", "10.00").getResponse().getContentAsString();
        String productId = JsonPath.read(json, "$.data.productId");

        mockMvc.perform(get("/api/v1/products").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(1)));
        mockMvc.perform(get("/api/v1/products/" + productId).header("X-Tenant-Id", OTHER_TENANT))
                .andExpect(status().isNotFound());
    }

    @Test
    void productEventsAreStagedToOutbox() throws Exception {
        createProduct("Eventful", "5.50");
        mockMvc.perform(get("/api/v1/outbox-events")
                        .header("X-Tenant-Id", TENANT)
                        .param("deliveryStatusCode", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data[?(@.eventTypeCode == 'PRODUCT_CREATED')]").exists());
    }
}
