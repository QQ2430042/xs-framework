package com.xsframework.api.customer;

import java.util.List;

/** Port of the customer domain. Consumed locally in the monolith, remotely in a split service. */
public interface CustomerPort {

    CustomerView create(CreateCustomerCommand command);

    CustomerView getById(String customerId);

    List<CustomerView> list();

    CustomerView activate(String customerId);

    CustomerView disable(String customerId);

    CustomerView changeLevel(String customerId, String customerLevel);

    /** Cross-domain lookup used by order placement to verify an active customer (ADR 0019). */
    CustomerView requireActiveCustomer(String customerId);
}
