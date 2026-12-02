package com.xsframework.api.order;

import java.math.BigDecimal;
import java.util.List;

public record OrderView(
        String orderId,
        String tenantId,
        String orderCode,
        String orderCustomerId,
        BigDecimal orderTotalAmount,
        String orderStatus,
        String orderRemark,
        List<OrderItemView> orderItems
) {
}
