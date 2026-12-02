package com.xsframework.starter.outbox.web;

import com.xsframework.api.authz.RequirePermission;
import com.xsframework.api.outbox.OutboxDispatchResult;
import com.xsframework.api.outbox.OutboxEventView;
import com.xsframework.api.outbox.OutboxPort;
import com.xsframework.starter.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Console endpoints for the outbox: inspection, manual dispatch and manual retry. */
@RestController
@RequestMapping("/api/v1/outbox-events")
@Tag(name = "Outbox")
public class OutboxController {

    private final OutboxPort outboxPort;

    public OutboxController(OutboxPort outboxPort) {
        this.outboxPort = outboxPort;
    }

    @GetMapping
    @RequirePermission("outbox:read")
    @Operation(operationId = "listOutboxEvents", summary = "List outbox events",
            description = "Lists staged events visible to the current tenant, optionally filtered by delivery status.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Listed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ApiResponse<List<OutboxEventView>> list(
            @Parameter(description = "Optional delivery status filter: PENDING, PUBLISHED or FAILED.")
            @RequestParam(required = false) String deliveryStatusCode) {
        return ApiResponse.ok(outboxPort.findByTenant(deliveryStatusCode));
    }

    @GetMapping("/{outboxEventId}")
    @RequirePermission("outbox:read")
    @Operation(operationId = "getOutboxEvent", summary = "Get an outbox event by id",
            description = "Returns one staged event belonging to the current tenant.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Outbox event not found")
    })
    public ApiResponse<OutboxEventView> get(
            @Parameter(description = "Outbox event identifier.") @PathVariable String outboxEventId) {
        return ApiResponse.ok(outboxPort.getById(outboxEventId));
    }

    @PostMapping("/dispatch")
    @RequirePermission("outbox:dispatch")
    @Operation(operationId = "dispatchOutboxEvents", summary = "Dispatch pending outbox events",
            description = "Runs one relay batch over due pending events for every tenant; returns the state-machine outcome.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Dispatched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid batch size"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ApiResponse<OutboxDispatchResult> dispatch(
            @Parameter(description = "Maximum rows to claim; capped by xs.outbox.dispatch-batch-size.")
            @RequestParam(required = false, defaultValue = "0") int batchSize) {
        return ApiResponse.ok(outboxPort.dispatchPending(batchSize));
    }

    @PostMapping("/{outboxEventId}/retry")
    @RequirePermission("outbox:retry")
    @Operation(operationId = "retryOutboxEvent", summary = "Requeue a failed outbox event",
            description = "Resets a FAILED event to PENDING with zero attempts so the relay can deliver it again.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Requeued"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Event is not in FAILED status"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Outbox event not found")
    })
    public ApiResponse<OutboxEventView> retry(
            @Parameter(description = "Outbox event identifier.") @PathVariable String outboxEventId) {
        return ApiResponse.ok(outboxPort.retry(outboxEventId));
    }
}
