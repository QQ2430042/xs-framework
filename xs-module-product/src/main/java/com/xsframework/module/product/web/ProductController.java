package com.xsframework.module.product.web;

import com.xsframework.api.authz.RequirePermission;
import com.xsframework.api.product.CreateProductCommand;
import com.xsframework.api.product.ProductPort;
import com.xsframework.api.product.ProductView;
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

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Product", description = "Tenant-private product master data")
public class ProductController {

    private final ProductPort productPort;

    public ProductController(ProductPort productPort) {
        this.productPort = productPort;
    }

    @PostMapping
    @RequirePermission("product:create")
    @Operation(operationId = "createProduct", summary = "Create a product",
            description = "Registers a tenant-private product; the product starts in DRAFT status.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ApiResponse<ProductView> create(@Valid @RequestBody CreateProductRequest request) {
        return ApiResponse.ok(productPort.create(new CreateProductCommand(
                request.productName(), request.productCategory(), request.productPrice(),
                request.productStock(), request.productRemark())));
    }

    @GetMapping("/{productId}")
    @Operation(operationId = "getProduct", summary = "Get a product by id",
            description = "Returns one product visible to the current tenant.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Product not found")
    })
    public ApiResponse<ProductView> get(
            @Parameter(description = "Product identifier.") @PathVariable String productId) {
        return ApiResponse.ok(productPort.getById(productId));
    }

    @GetMapping
    @Operation(operationId = "listProducts", summary = "List products",
            description = "Lists products visible to the current tenant.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Listed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ApiResponse<List<ProductView>> list() {
        return ApiResponse.ok(productPort.list());
    }

    @PostMapping("/{productId}/on-sale")
    @RequirePermission("product:on-sale")
    @Operation(operationId = "onSaleProduct", summary = "Put a product on sale",
            description = "Sets product status to ON_SALE from DRAFT or OFF_SALE.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "On sale"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Status conflict or missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Product not found")
    })
    public ApiResponse<ProductView> onSale(
            @Parameter(description = "Product identifier.") @PathVariable String productId) {
        return ApiResponse.ok(productPort.onSale(productId));
    }

    @PostMapping("/{productId}/off-sale")
    @RequirePermission("product:off-sale")
    @Operation(operationId = "offSaleProduct", summary = "Take a product off sale",
            description = "Sets product status to OFF_SALE; order placement then rejects this product.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Off sale"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Status conflict or missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Product not found")
    })
    public ApiResponse<ProductView> offSale(
            @Parameter(description = "Product identifier.") @PathVariable String productId) {
        return ApiResponse.ok(productPort.offSale(productId));
    }

    @PatchMapping("/{productId}/price")
    @RequirePermission("product:price")
    @Operation(operationId = "changeProductPrice", summary = "Change product price",
            description = "Changes the product price to a non-negative amount.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Price changed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid price or missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Product not found")
    })
    public ApiResponse<ProductView> changePrice(
            @Parameter(description = "Product identifier.") @PathVariable String productId,
            @Parameter(description = "New non-negative product price.") @RequestParam BigDecimal productPrice) {
        return ApiResponse.ok(productPort.changePrice(productId, productPrice));
    }

    public record CreateProductRequest(
            @NotBlank String productName,
            String productCategory,
            BigDecimal productPrice,
            int productStock,
            String productRemark
    ) {
    }
}
