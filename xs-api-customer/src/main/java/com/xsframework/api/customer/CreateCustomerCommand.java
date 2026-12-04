package com.xsframework.api.customer;

/** Command to register a new customer. A new customer starts in ACTIVE status (ADR 0019). */
public record CreateCustomerCommand(
        String customerName,
        String customerLevel,
        String customerPhone,
        String customerEmail,
        String customerRemark
) {
}
