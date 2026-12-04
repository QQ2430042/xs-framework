package com.xsframework.api.product;

import java.math.BigDecimal;

/** Command to register a new product. A new product starts in DRAFT status (ADR 0020). */
public record CreateProductCommand(
        String productName,
        String productCategory,
        BigDecimal productPrice,
        int productStock,
        String productRemark
) {
}
