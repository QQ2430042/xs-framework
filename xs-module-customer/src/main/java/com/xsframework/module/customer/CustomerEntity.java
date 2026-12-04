package com.xsframework.module.customer;

import com.xsframework.api.customer.CustomerLevel;
import com.xsframework.starter.data.BaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** Tenant-private customer master record. A new customer starts in ACTIVE status (ADR 0019). */
@Entity
@Table(name = "st_customer")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "customer_id", length = 36, nullable = false))
public class CustomerEntity extends BaseEntity {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_DISABLED = "DISABLED";

    @Column(name = "customer_code", length = 16, nullable = false)
    private String customerCode;

    @Column(name = "customer_name", length = 128, nullable = false)
    private String customerName;

    @Column(name = "customer_level", length = 16, nullable = false)
    private String customerLevel;

    @Column(name = "customer_status", length = 16, nullable = false)
    private String customerStatus;

    @Column(name = "customer_phone", length = 32)
    private String customerPhone;

    @Column(name = "customer_email", length = 128)
    private String customerEmail;

    @Column(name = "customer_remark", length = 255)
    private String customerRemark;

    protected CustomerEntity() {
    }

    private CustomerEntity(String customerCode, String customerName, String customerLevel,
                           String customerPhone, String customerEmail, String customerRemark) {
        this.customerCode = customerCode;
        this.customerName = customerName;
        this.customerLevel = customerLevel;
        this.customerPhone = customerPhone;
        this.customerEmail = customerEmail;
        this.customerRemark = customerRemark;
        this.customerStatus = STATUS_ACTIVE;
    }

    public static CustomerEntity create(String customerCode, String customerName, String customerLevel,
                                        String customerPhone, String customerEmail, String customerRemark) {
        return new CustomerEntity(customerCode, customerName, customerLevel,
                customerPhone, customerEmail, customerRemark);
    }

    public boolean isActive() {
        return STATUS_ACTIVE.equals(customerStatus);
    }

    public void markStatus(String targetStatus) {
        this.customerStatus = targetStatus;
    }

    public void changeLevel(String targetLevel) {
        this.customerLevel = targetLevel;
    }

    public String getCustomerCode() { return customerCode; }
    public String getCustomerName() { return customerName; }
    public String getCustomerLevel() { return customerLevel; }
    public String getCustomerStatus() { return customerStatus; }
    public String getCustomerPhone() { return customerPhone; }
    public String getCustomerEmail() { return customerEmail; }
    public String getCustomerRemark() { return customerRemark; }
}
