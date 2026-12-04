package com.xsframework.it;

import com.jayway.jsonpath.JsonPath;
import com.xsframework.api.outbox.OutboxEventView;
import com.xsframework.api.outbox.OutboxPort;
import com.xsframework.app.monolith.MonolithApplication;
import com.xsframework.common.TenantContext;
import com.xsframework.starter.outbox.OutboxDeliveryPort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Relay failure path (ADR 0012): PENDING -> PENDING (retry) -> FAILED -> PENDING (manual retry).
 * A failing delivery sink is injected as the primary OutboxDeliveryPort.
 */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_outbox_failure;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "xs.customer.order-validation-enabled=false",
                "xs.outbox.max-delivery-attempts=2",
                "xs.outbox.retry-backoff-seconds=0"
        })
@AutoConfigureMockMvc
@Import(OutboxRelayFailureIntegrationTest.FailingDeliveryConfiguration.class)
class OutboxRelayFailureIntegrationTest {

    @TestConfiguration
    static class FailingDeliveryConfiguration {
        @Bean
        @Primary
        OutboxDeliveryPort failingOutboxDeliveryPort() {
            return event -> {
                throw new IllegalStateException("delivery sink unavailable");
            };
        }
    }

    private static final String TENANT = "outbox-failure-tenant";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OutboxPort outboxPort;

    @Test
    void exhaustedAttemptsMarkFailedAndManualRetryRequeues() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/orders")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderCustomerId\":\"customer-001\","
                                + "\"orderItems\":[{\"productName\":\"Mouse\",\"itemQuantity\":1,"
                                + "\"itemUnitPrice\":3.00}]}"))
                .andExpect(status().isOk())
                .andReturn();
        String orderId = JsonPath.read(created.getResponse().getContentAsString(), "$.data.orderId");

        String eventId = TenantContext.call(TENANT, () -> outboxPort.findByTenant("PENDING"))
                .stream()
                .filter(event -> orderId.equals(event.aggregateId()))
                .findFirst()
                .orElseThrow()
                .outboxEventId();

        // First attempt fails but has attempts left: stays PENDING with a retry scheduled.
        MvcResult first = mockMvc.perform(post("/api/v1/outbox-events/dispatch")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(((Number) JsonPath.read(first.getResponse().getContentAsString(),
                "$.data.retriedCount")).intValue() >= 1);

        OutboxEventView retrying = TenantContext.call(TENANT, () -> outboxPort.getById(eventId));
        assertEquals("PENDING", retrying.deliveryStatusCode());
        assertEquals(1, retrying.deliveryAttemptCount());
        assertNotNull(retrying.nextRetryAt());
        assertNotNull(retrying.lastErrorMessage());
        assertNull(retrying.publishedAt());

        // Second attempt exhausts the budget: FAILED.
        MvcResult second = mockMvc.perform(post("/api/v1/outbox-events/dispatch")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(((Number) JsonPath.read(second.getResponse().getContentAsString(),
                "$.data.failedCount")).intValue() >= 1);

        OutboxEventView failed = TenantContext.call(TENANT, () -> outboxPort.getById(eventId));
        assertEquals("FAILED", failed.deliveryStatusCode());
        assertEquals(2, failed.deliveryAttemptCount());
        assertNotNull(failed.lastErrorMessage());

        // Manual requeue resets the state machine.
        mockMvc.perform(post("/api/v1/outbox-events/" + eventId + "/retry")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deliveryStatusCode").value("PENDING"))
                .andExpect(jsonPath("$.data.deliveryAttemptCount").value(0));

        OutboxEventView requeued = TenantContext.call(TENANT, () -> outboxPort.getById(eventId));
        assertEquals("PENDING", requeued.deliveryStatusCode());
        assertEquals(0, requeued.deliveryAttemptCount());
        assertNull(requeued.lastErrorMessage());
        assertNull(requeued.publishedAt());
    }
}
