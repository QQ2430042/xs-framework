package com.xsframework.it;

import com.jayway.jsonpath.JsonPath;
import com.xsframework.api.outbox.OutboxEvent;
import com.xsframework.api.outbox.OutboxEventView;
import com.xsframework.api.outbox.OutboxPort;
import com.xsframework.app.monolith.MonolithApplication;
import com.xsframework.common.Ids;
import com.xsframework.common.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Transactional outbox on the monolith assembly (ADR 0003 / ADR 0012): business writes
 * stage an event in the same transaction, the relay publishes it, the console is tenant
 * scoped, and a rolled-back caller transaction leaves no staged event behind.
 */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_outbox_api;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "xs.customer.order-validation-enabled=false"
        })
@AutoConfigureMockMvc
class OutboxApiIntegrationTest {

    private static final String TENANT = "outbox-tenant";
    private static final String ORDER_ITEMS =
            "\"orderItems\":["
                    + "{\"productName\":\"Keyboard\",\"itemQuantity\":2,\"itemUnitPrice\":10.00}]";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OutboxPort outboxPort;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private String createOrder(String remark) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/orders")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderCustomerId\":\"customer-001\",\"orderRemark\":\"" + remark + "\","
                                + ORDER_ITEMS + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.data.orderId");
    }

    private List<OutboxEventView> pendingEvents() {
        return TenantContext.call(TENANT, () -> outboxPort.findByTenant("PENDING"));
    }

    private OutboxEventView eventFor(String orderId) {
        return pendingEvents().stream()
                .filter(event -> orderId.equals(event.aggregateId()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void businessWriteStagesEventInSameTransaction() throws Exception {
        long before = pendingEvents().size();
        String orderId = createOrder("staged");

        List<OutboxEventView> events = pendingEvents();
        assertEquals(before + 1, events.size());
        OutboxEventView staged = events.stream()
                .filter(event -> orderId.equals(event.aggregateId()))
                .findFirst()
                .orElseThrow();
        assertEquals("ORDER_CREATED", staged.eventTypeCode());
        assertEquals("ORDER", staged.aggregateTypeCode());
        assertEquals(TENANT, staged.tenantId());
        assertEquals("PENDING", staged.deliveryStatusCode());
        assertEquals(0, staged.deliveryAttemptCount());
        assertTrue(staged.outboxEventCode().startsWith("OE"));
        assertNotNull(staged.eventId());
        assertNotNull(staged.occurredAt());
        assertNotNull(staged.nextRetryAt());
        assertNull(staged.publishedAt());
        assertTrue(staged.eventPayloadJson().contains(orderId));
        assertTrue(staged.eventPayloadJson().contains("\"orderStatus\":\"CREATED\""));
    }

    @Test
    void failedBusinessValidationLeavesNoEvent() throws Exception {
        long before = pendingEvents().size();
        mockMvc.perform(post("/api/v1/orders")
                        .header("X-Tenant-Id", TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderCustomerId\":\"customer-001\",\"orderItems\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ORDER_ITEMS_REQUIRED"));
        assertEquals(before, pendingEvents().size());
    }

    @Test
    void appendJoinsCallerTransactionAndRollsBackWithIt() {
        String eventId = Ids.uuid();
        transactionTemplate.executeWithoutResult(status -> {
            TenantContext.call(TENANT, () -> {
                outboxPort.append(new OutboxEvent(eventId, TENANT, Instant.now(),
                        "ORDER_ROLLBACK_PROBE", "ORDER", eventId, "{}"));
                return null;
            });
            status.setRollbackOnly();
        });

        List<OutboxEventView> all = TenantContext.call(TENANT, () -> outboxPort.findByTenant(null));
        assertTrue(all.stream().noneMatch(event -> eventId.equals(event.eventId())));
    }

    @Test
    void dispatchPublishesPendingEvents() throws Exception {
        String orderId = createOrder("dispatch");
        String eventId = eventFor(orderId).outboxEventId();

        MvcResult result = mockMvc.perform(post("/api/v1/outbox-events/dispatch")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn();
        String json = result.getResponse().getContentAsString();
        assertTrue(((Number) JsonPath.read(json, "$.data.publishedCount")).intValue() >= 1);

        OutboxEventView published = TenantContext.call(TENANT, () -> outboxPort.getById(eventId));
        assertEquals("PUBLISHED", published.deliveryStatusCode());
        assertEquals(1, published.deliveryAttemptCount());
        assertNotNull(published.publishedAt());
        assertNull(published.lastErrorMessage());
    }

    @Test
    void tenantIsolationOnOutboxConsole() throws Exception {
        String orderId = createOrder("isolated");
        String eventId = eventFor(orderId).outboxEventId();

        mockMvc.perform(get("/api/v1/outbox-events").header("X-Tenant-Id", "outbox-other-tenant"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(get("/api/v1/outbox-events/" + eventId)
                        .header("X-Tenant-Id", "outbox-other-tenant"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void missingEventAndIllegalRetryAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/outbox-events/does-not-exist").header("X-Tenant-Id", TENANT))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        String orderId = createOrder("retry-guard");
        String eventId = eventFor(orderId).outboxEventId();
        mockMvc.perform(post("/api/v1/outbox-events/" + eventId + "/retry")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OUTBOX_RETRY_NOT_ALLOWED"));
    }
}
