package com.xsframework.api.order;

import java.util.List;

/** Port of the order domain. Consumed locally in the monolith, remotely in a split service. */
public interface OrderPort {

    OrderView create(CreateOrderCommand command);

    OrderView getById(String orderId);

    List<OrderView> list();

    OrderView pay(String orderId);

    OrderView cancel(String orderId);
}
