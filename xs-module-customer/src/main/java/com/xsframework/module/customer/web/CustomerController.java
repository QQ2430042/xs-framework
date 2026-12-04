package com.xsframework.module.customer.web;

import com.xsframework.api.authz.RequirePermission;
import com.xsframework.api.customer.CustomerLevel;
import com.xsframework.api.customer.CustomerPort;
import com.xsframework.api.customer.CustomerView;
import com.xsframework.api.customer.CreateCustomerCommand;
import com.xsframework.starter.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/customers")
@Tag(name = "Customer", description = "Tenant-private customer master data")
public class CustomerController {

    private final CustomerPort customerPort;

    public CustomerController(CustomerPort customerPort) {
        this.customerPort = customerPort;
    }

    @PostMapping
    @RequirePermission("customer:create")
    @Operation(operationId = "createCustomer", summary = "Create a customer",
            description = "Registers a tenant-private customer; the customer starts in ACTIVE status.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ApiResponse<CustomerView> create(@Valid @RequestBody CreateCustomerRequest request) {
        return ApiResponse.ok(customerPort.create(new CreateCustomerCommand(
                request.customerName(), request.customerLevel(), request.customerPhone(),
                request.customerEmail(), request.customerRemark())));
    }

    @GetMapping("/{customerId}")
    @Operation(operationId = "getCustomer", summary = "Get a customer by id",
            description = "Returns one customer visible to the current tenant.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Customer not found")
    })
    public ApiResponse<CustomerView> get(
            @Parameter(description = "Customer identifier.") @PathVariable String customerId) {
        return ApiResponse.ok(customerPort.getById(customerId));
    }

    @GetMapping
    @Operation(operationId = "listCustomers", summary = "List customers",
            description = "Lists customers visible to the current tenant.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Listed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ApiResponse<List<CustomerView>> list() {
        return ApiResponse.ok(customerPort.list());
    }

    @PostMapping("/{customerId}/activate")
    @RequirePermission("customer:activate")
    @Operation(operationId = "activateCustomer", summary = "Activate a customer",
            description = "Sets customer status to ACTIVE.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Activated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Customer not found")
    })
    public ApiResponse<CustomerView> activate(
            @Parameter(description = "Customer identifier.") @PathVariable String customerId) {
        return ApiResponse.ok(customerPort.activate(customerId));
    }

    @PostMapping("/{customerId}/disable")
    @RequirePermission("customer:disable")
    @Operation(operationId = "disableCustomer", summary = "Disable a customer",
            description = "Sets customer status to DISABLED; order placement then rejects this customer.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Disabled"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Customer not found")
    })
    public ApiResponse<CustomerView> disable(
            @Parameter(description = "Customer identifier.") @PathVariable String customerId) {
        return ApiResponse.ok(customerPort.disable(customerId));
    }

    @PatchMapping("/{customerId}/level")
    @RequirePermission("customer:level")
    @Operation(operationId = "changeCustomerLevel", summary = "Change customer level",
            description = "Changes the customer tier to NORMAL, VIP or SVIP.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Level changed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid level or missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Customer not found")
    })
    public ApiResponse<CustomerView> changeLevel(
            @Parameter(description = "Customer identifier.") @PathVariable String customerId,
            @Parameter(description = "Target customer tier: NORMAL, VIP or SVIP.") @RequestParam String customerLevel) {
        return ApiResponse.ok(customerPort.changeLevel(customerId, customerLevel));
    }

    public record CreateCustomerRequest(
            @NotBlank String customerName,
            String customerLevel,
            String customerPhone,
            String customerEmail,
            String customerRemark
    ) {
    }
}
