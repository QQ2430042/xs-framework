package com.xsframework.api.product;

import java.math.BigDecimal;

public record ProductView(
        String productId,
        String tenantId,
        String productCode,
        String productName,
        String productCategory,
        BigDecimal productPrice,
        int productStock,
        String productStatus,
        String productRemark
) {
}
