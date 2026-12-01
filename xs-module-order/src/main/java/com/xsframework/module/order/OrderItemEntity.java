package com.xsframework.module.order;

import com.xsframework.starter.data.BaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;

/** Tenant-private order line item. Product name is a snapshot (no product domain yet). */
@Entity
@Table(name = "st_order_item")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "order_item_id", length = 36, nullable = false))
public class OrderItemEntity extends BaseEntity {

    @Column(name = "order_item_code", length = 16, nullable = false)
    private String orderItemCode;

    @Column(name = "order_id", length = 36, nullable = false)
    private String orderId;

    @Column(name = "product_name", length = 128, nullable = false)
    private String productName;

    @Column(name = "item_quantity", nullable = false)
    private int itemQuantity;

    @Column(name = "item_unit_price", precision = 18, scale = 2, nullable = false)
    private BigDecimal itemUnitPrice;

    @Column(name = "item_line_amount", precision = 18, scale = 2, nullable = false)
    private BigDecimal itemLineAmount;

    protected OrderItemEntity() {
    }

    private OrderItemEntity(String orderItemCode, String orderId, String productName,
                            int itemQuantity, BigDecimal itemUnitPrice, BigDecimal itemLineAmount) {
        this.orderItemCode = orderItemCode;
        this.orderId = orderId;
        this.productName = productName;
        this.itemQuantity = itemQuantity;
        this.itemUnitPrice = itemUnitPrice;
        this.itemLineAmount = itemLineAmount;
    }

    public static OrderItemEntity create(String orderItemCode, String orderId, String productName,
                                         int itemQuantity, BigDecimal itemUnitPrice,
                                         BigDecimal itemLineAmount) {
        return new OrderItemEntity(orderItemCode, orderId, productName,
                itemQuantity, itemUnitPrice, itemLineAmount);
    }

    public String getOrderItemCode() { return orderItemCode; }
    public String getOrderId() { return orderId; }
    public String getProductName() { return productName; }
    public int getItemQuantity() { return itemQuantity; }
    public BigDecimal getItemUnitPrice() { return itemUnitPrice; }
    public BigDecimal getItemLineAmount() { return itemLineAmount; }
}
