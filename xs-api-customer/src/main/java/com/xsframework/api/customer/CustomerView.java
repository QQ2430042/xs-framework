package com.xsframework.api.customer;

public record CustomerView(
        String customerId,
        String tenantId,
        String customerCode,
        String customerName,
        String customerLevel,
        String customerStatus,
        String customerPhone,
        String customerEmail,
        String customerRemark
) {
}
