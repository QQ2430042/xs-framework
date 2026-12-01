package com.xsframework.api.order;

import java.math.BigDecimal;

public record OrderItemView(
        String orderItemId,
        String orderItemCode,
        String orderId,
        String productName,
        int itemQuantity,
        BigDecimal itemUnitPrice,
        BigDecimal itemLineAmount
) {
}
