package com.xsframework.api.order;

import java.util.List;

/** Command to create an order with its line items in one transaction. */
public record CreateOrderCommand(
        String orderCustomerId,
        String orderProductId,
        String orderRemark,
        List<OrderItemCommand> orderItems
) {
}
