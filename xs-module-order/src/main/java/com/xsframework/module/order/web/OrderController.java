package com.xsframework.module.order.web;

import com.xsframework.api.authz.RequirePermission;
import com.xsframework.api.order.CreateOrderCommand;
import com.xsframework.api.order.OrderItemCommand;
import com.xsframework.api.order.OrderPort;
import com.xsframework.api.order.OrderView;
import com.xsframework.starter.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Order")
public class OrderController {

    private final OrderPort orderPort;

    public OrderController(OrderPort orderPort) {
        this.orderPort = orderPort;
    }

    @PostMapping
    @RequirePermission("order:create")
    @Operation(operationId = "createOrder", summary = "Create an order",
            description = "Creates an order and its line items in one transaction; the total is the sum of line amounts.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ApiResponse<OrderView> create(@Valid @RequestBody CreateOrderRequest request) {
        List<OrderItemCommand> orderItems = request.orderItems() == null
                ? List.of()
                : request.orderItems().stream()
                        .map(item -> new OrderItemCommand(item.productName(), item.itemQuantity(), item.itemUnitPrice()))
                        .toList();
        return ApiResponse.ok(orderPort.create(
                new CreateOrderCommand(request.orderCustomerId(), request.orderProductId(),
                        request.orderRemark(), orderItems)));
    }

    @GetMapping("/{orderId}")
    @Operation(operationId = "getOrder", summary = "Get an order by id",
            description = "Returns one order with its line items, visible to the current tenant.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Order not found")
    })
    public ApiResponse<OrderView> get(
            @Parameter(description = "Order identifier.") @PathVariable String orderId) {
        return ApiResponse.ok(orderPort.getById(orderId));
    }

    @GetMapping
    @Operation(operationId = "listOrders", summary = "List orders",
            description = "Lists orders visible to the current tenant.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Listed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ApiResponse<List<OrderView>> list() {
        return ApiResponse.ok(orderPort.list());
    }

    @PostMapping("/{orderId}/pay")
    @RequirePermission("order:pay")
    @Operation(operationId = "payOrder", summary = "Pay an order",
            description = "Transitions a CREATED order to PAID; a non-CREATED order is rejected.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Paid"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Order status conflict"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Order not found")
    })
    public ApiResponse<OrderView> pay(
            @Parameter(description = "Order identifier.") @PathVariable String orderId) {
        return ApiResponse.ok(orderPort.pay(orderId));
    }

    @PostMapping("/{orderId}/cancel")
    @RequirePermission("order:cancel")
    @Operation(operationId = "cancelOrder", summary = "Cancel an order",
            description = "Transitions a CREATED order to CANCELLED; a non-CREATED order is rejected.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Cancelled"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Order status conflict"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Order not found")
    })
    public ApiResponse<OrderView> cancel(
            @Parameter(description = "Order identifier.") @PathVariable String orderId) {
        return ApiResponse.ok(orderPort.cancel(orderId));
    }

    public record CreateOrderRequest(@NotBlank String orderCustomerId, String orderProductId,
                                     String orderRemark, List<OrderItemRequest> orderItems) {
    }

    public record OrderItemRequest(@NotBlank String productName, int itemQuantity,
                                   BigDecimal itemUnitPrice) {
    }
}
