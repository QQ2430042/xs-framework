package com.xsframework.module.authz.web;

import com.xsframework.api.authz.AuthzPort;
import com.xsframework.api.authz.BindPermissionCommand;
import com.xsframework.api.authz.BindUserRoleCommand;
import com.xsframework.api.authz.CreatePermissionPointCommand;
import com.xsframework.api.authz.CreateRoleCommand;
import com.xsframework.api.authz.PermissionPointView;
import com.xsframework.api.authz.RolePermissionView;
import com.xsframework.api.authz.RoleView;
import com.xsframework.api.authz.UserRoleView;
import com.xsframework.starter.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/authz")
@Tag(name = "Authorization")
public class AuthzController {

    private final AuthzPort authzPort;

    public AuthzController(AuthzPort authzPort) {
        this.authzPort = authzPort;
    }

    // ---- permission points (global) ----

    @PostMapping("/permission-points")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing tenant context")
    })
    @Operation(operationId = "createPermissionPoint", summary = "Create a permission point",
            description = "Creates a global permission-point definition.")
    public ApiResponse<PermissionPointView> createPermissionPoint(
            @Valid @RequestBody CreatePermissionPointRequest request) {
        return ApiResponse.ok(authzPort.createPermissionPoint(
                new CreatePermissionPointCommand(request.permissionKey(), request.permissionDesc())));
    }

    @GetMapping("/permission-points")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing tenant context")
    })
    @Operation(operationId = "listPermissionPoints", summary = "List permission points",
            description = "Lists all active global permission points.")
    public ApiResponse<List<PermissionPointView>> listPermissionPoints() {
        return ApiResponse.ok(authzPort.listPermissionPoints());
    }

    // ---- roles (tenant-private) ----

    @PostMapping("/roles")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing tenant context")
    })
    @Operation(operationId = "createRole", summary = "Create a role",
            description = "Creates a tenant-private role.")
    public ApiResponse<RoleView> createRole(@Valid @RequestBody CreateRoleRequest request) {
        return ApiResponse.ok(authzPort.createRole(new CreateRoleCommand(request.roleName())));
    }

    @GetMapping("/roles")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing tenant context")
    })
    @Operation(operationId = "listRoles", summary = "List roles",
            description = "Lists active roles in the current tenant.")
    public ApiResponse<List<RoleView>> listRoles() {
        return ApiResponse.ok(authzPort.listRoles());
    }

    // ---- bindings ----

    @PostMapping("/role-permissions")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing tenant context")
    })
    @Operation(operationId = "bindPermission", summary = "Bind permission to role",
            description = "Binds a permission point to a role in the current tenant.")
    public ApiResponse<RolePermissionView> bindPermission(@Valid @RequestBody BindPermissionRequest request) {
        return ApiResponse.ok(authzPort.bindPermission(
                new BindPermissionCommand(request.roleId(), request.permissionPointId())));
    }

    @GetMapping("/role-permissions")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing tenant context")
    })
    @Operation(operationId = "listRolePermissions", summary = "List role permissions",
            description = "Lists permission bindings for a role.")
    public ApiResponse<List<RolePermissionView>> listRolePermissions(@RequestParam String roleId) {
        return ApiResponse.ok(authzPort.listRolePermissions(roleId));
    }

    @PostMapping("/user-roles")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing tenant context")
    })
    @Operation(operationId = "bindUserRole", summary = "Bind role to user",
            description = "Binds a user (JWT sub) to a role in the current tenant.")
    public ApiResponse<UserRoleView> bindUserRole(@Valid @RequestBody BindUserRoleRequest request) {
        return ApiResponse.ok(authzPort.bindUserRole(
                new BindUserRoleCommand(request.userId(), request.roleId())));
    }

    @GetMapping("/user-roles")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing tenant context")
    })
    @Operation(operationId = "listUserRoles", summary = "List user roles",
            description = "Lists role bindings for a user.")
    public ApiResponse<List<UserRoleView>> listUserRoles(@RequestParam String userId) {
        return ApiResponse.ok(authzPort.listUserRoles(userId));
    }

    public record CreatePermissionPointRequest(@NotBlank String permissionKey, String permissionDesc) {
    }

    public record CreateRoleRequest(@NotBlank String roleName) {
    }

    public record BindPermissionRequest(@NotBlank String roleId, @NotBlank String permissionPointId) {
    }

    public record BindUserRoleRequest(@NotBlank String userId, @NotBlank String roleId) {
    }
}
