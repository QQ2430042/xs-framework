package com.xsframework.api.order;

import java.math.BigDecimal;

/** One line item requested when creating an order. */
public record OrderItemCommand(
        String productName,
        int itemQuantity,
        BigDecimal itemUnitPrice
) {
}
