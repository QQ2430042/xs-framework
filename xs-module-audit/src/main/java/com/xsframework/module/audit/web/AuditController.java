package com.xsframework.module.audit.web;

import com.xsframework.api.audit.AuditEventView;
import com.xsframework.api.audit.AuditPort;
import com.xsframework.api.audit.AuditQuery;
import com.xsframework.api.audit.RecordAuditCommand;
import com.xsframework.starter.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/audit-events")
@Tag(name = "Audit")
public class AuditController {

    private final AuditPort auditPort;

    public AuditController(AuditPort auditPort) {
        this.auditPort = auditPort;
    }

    @PostMapping
    @Operation(
            operationId = "recordAuditEvent",
            summary = "Append an audit event",
            description = "Appends one immutable audit event to the control-plane log."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Recorded"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context or invalid payload")
    })
    public ApiResponse<AuditEventView> record(@Valid @RequestBody RecordAuditRequest request) {
        return ApiResponse.ok(auditPort.record(new RecordAuditCommand(
                request.tenantId(), request.actorId(), request.actorCode(), request.actorType(),
                request.actionCode(), request.targetType(), request.targetId(), request.outcomeCode(),
                request.detailJson(), request.sourceIp())));
    }

    @GetMapping("/{auditEventId}")
    @Operation(
            operationId = "getAuditEventById",
            summary = "Get an audit event by id",
            description = "Returns a single audit event by its identifier."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Not found")
    })
    public ApiResponse<AuditEventView> getById(@PathVariable String auditEventId) {
        return ApiResponse.ok(auditPort.getById(auditEventId));
    }

    @GetMapping
    @Operation(
            operationId = "queryAuditEvents",
            summary = "Query audit events",
            description = "Cross-tenant query with optional tenant, action and time-range filters."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Matched events"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid query parameters")
    })
    public ApiResponse<List<AuditEventView>> query(
            @RequestParam(required = false) String tenantId,
            @RequestParam(required = false) String actionCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ApiResponse.ok(auditPort.query(new AuditQuery(tenantId, actionCode, from, to)));
    }

    public record RecordAuditRequest(
            @NotBlank String tenantId,
            String actorId,
            String actorCode,
            String actorType,
            @NotBlank String actionCode,
            String targetType,
            String targetId,
            String outcomeCode,
            String detailJson,
            String sourceIp
    ) {
    }
}
