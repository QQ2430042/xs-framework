package com.xsframework.module.config.web;

import com.xsframework.api.config.ConfigPort;
import com.xsframework.api.config.ConfigView;
import com.xsframework.api.config.UpsertConfigCommand;
import com.xsframework.starter.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/config-items")
@Tag(name = "Config")
public class ConfigController {

    private final ConfigPort configPort;

    public ConfigController(ConfigPort configPort) {
        this.configPort = configPort;
    }

    @GetMapping
    @Operation(
            operationId = "listConfigItems",
            summary = "List active config items",
            description = "Lists all active configuration items in the current tenant."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Listed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context")
    })
    public ApiResponse<List<ConfigView>> list() {
        return ApiResponse.ok(configPort.list());
    }

    @GetMapping("/resolve")
    @Operation(
            operationId = "getConfigItem",
            summary = "Resolve a config value by key",
            description = "Returns the active configuration for the given key in the current tenant, or null."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Resolved"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context")
    })
    public ApiResponse<ConfigView> get(@RequestParam String configKey) {
        return ApiResponse.ok(configPort.get(configKey));
    }

    @PostMapping
    @Operation(
            operationId = "createConfigItem",
            summary = "Create a config item",
            description = "Creates a new tenant-scoped configuration item."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Key conflict or missing tenant context")
    })
    public ApiResponse<ConfigView> create(@Valid @RequestBody UpsertConfigRequest request) {
        return ApiResponse.ok(configPort.upsert(new UpsertConfigCommand(
                request.configKey(), request.configValue(), request.configType())));
    }

    @PutMapping("/{configItemId}")
    @Operation(
            operationId = "updateConfigItem",
            summary = "Update a config item",
            description = "Creates or updates the configuration item identified by the key in the body."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context or invalid payload")
    })
    public ApiResponse<ConfigView> update(@PathVariable String configItemId,
                                          @Valid @RequestBody UpsertConfigRequest request) {
        return ApiResponse.ok(configPort.upsert(new UpsertConfigCommand(
                request.configKey(), request.configValue(), request.configType())));
    }

    @PatchMapping("/{configItemId}/disable")
    @Operation(
            operationId = "disableConfigItem",
            summary = "Disable a config item",
            description = "Marks a configuration item as DISABLED so it is excluded from resolution."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Disabled"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Not found")
    })
    public ApiResponse<Void> disable(@PathVariable String configItemId) {
        configPort.disable(configItemId);
        return ApiResponse.ok(null);
    }

    public record UpsertConfigRequest(
            @NotBlank String configKey,
            String configValue,
            String configType
    ) {
    }
}
