package com.xsframework.module.order;

import com.xsframework.starter.data.BaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;

/** Tenant-private order header. The total is the sum of its line amounts. */
@Entity
@Table(name = "st_order")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "order_id", length = 36, nullable = false))
public class OrderEntity extends BaseEntity {

    @Column(name = "order_code", length = 16, nullable = false)
    private String orderCode;

    @Column(name = "order_customer_id", length = 36, nullable = false)
    private String orderCustomerId;

    @Column(name = "order_total_amount", precision = 18, scale = 2, nullable = false)
    private BigDecimal orderTotalAmount;

    @Column(name = "order_status", length = 16, nullable = false)
    private String orderStatus;

    @Column(name = "order_remark", length = 255)
    private String orderRemark;

    protected OrderEntity() {
    }

    private OrderEntity(String orderCode, String orderCustomerId,
                        BigDecimal orderTotalAmount, String orderRemark) {
        this.orderCode = orderCode;
        this.orderCustomerId = orderCustomerId;
        this.orderTotalAmount = orderTotalAmount;
        this.orderRemark = orderRemark;
        this.orderStatus = "CREATED";
    }

    public static OrderEntity create(String orderCode, String orderCustomerId,
                                     BigDecimal orderTotalAmount, String orderRemark) {
        return new OrderEntity(orderCode, orderCustomerId, orderTotalAmount, orderRemark);
    }

    public boolean isCreated() {
        return "CREATED".equals(orderStatus);
    }

    public void markStatus(String targetStatus) {
        this.orderStatus = targetStatus;
    }

    public String getOrderCode() { return orderCode; }
    public String getOrderCustomerId() { return orderCustomerId; }
    public BigDecimal getOrderTotalAmount() { return orderTotalAmount; }
    public String getOrderStatus() { return orderStatus; }
    public String getOrderRemark() { return orderRemark; }
}
