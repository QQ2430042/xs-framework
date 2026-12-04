package com.xsframework.api.product;

import java.util.List;

/** Port of the product domain. Consumed locally in the monolith, remotely in a split service. */
public interface ProductPort {

    ProductView create(CreateProductCommand command);

    ProductView getById(String productId);

    List<ProductView> list();

    ProductView onSale(String productId);

    ProductView offSale(String productId);

    ProductView changePrice(String productId, java.math.BigDecimal productPrice);

    /** Cross-domain lookup used by order placement to verify an on-sale product (ADR 0020). */
    ProductView requireOnSaleProduct(String productId);
}
