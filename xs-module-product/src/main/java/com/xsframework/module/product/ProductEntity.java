package com.xsframework.module.product;

import com.xsframework.api.product.ProductStatus;
import com.xsframework.starter.data.BaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;

/** Tenant-private product master record. A new product starts in DRAFT status (ADR 0020). */
@Entity
@Table(name = "st_product")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "product_id", length = 36, nullable = false))
public class ProductEntity extends BaseEntity {

    public static final String STATUS_DRAFT = ProductStatus.DRAFT;
    public static final String STATUS_ON_SALE = ProductStatus.ON_SALE;
    public static final String STATUS_OFF_SALE = ProductStatus.OFF_SALE;

    @Column(name = "product_code", length = 16, nullable = false)
    private String productCode;

    @Column(name = "product_name", length = 128, nullable = false)
    private String productName;

    @Column(name = "product_category", length = 32)
    private String productCategory;

    @Column(name = "product_price", precision = 19, scale = 2, nullable = false)
    private BigDecimal productPrice;

    @Column(name = "product_stock", nullable = false)
    private int productStock;

    @Column(name = "product_status", length = 16, nullable = false)
    private String productStatus;

    @Column(name = "product_remark", length = 255)
    private String productRemark;

    protected ProductEntity() {
    }

    private ProductEntity(String productCode, String productName, String productCategory,
                          BigDecimal productPrice, int productStock, String productRemark) {
        this.productCode = productCode;
        this.productName = productName;
        this.productCategory = productCategory;
        this.productPrice = productPrice;
        this.productStock = productStock;
        this.productRemark = productRemark;
        this.productStatus = STATUS_DRAFT;
    }

    public static ProductEntity create(String productCode, String productName, String productCategory,
                                       BigDecimal productPrice, int productStock, String productRemark) {
        return new ProductEntity(productCode, productName, productCategory,
                productPrice, productStock, productRemark);
    }

    public boolean isOnSale() {
        return STATUS_ON_SALE.equals(productStatus);
    }

    public void markStatus(String targetStatus) {
        this.productStatus = targetStatus;
    }

    public void changePrice(BigDecimal targetPrice) {
        this.productPrice = targetPrice;
    }

    public String getProductCode() { return productCode; }
    public String getProductName() { return productName; }
    public String getProductCategory() { return productCategory; }
    public BigDecimal getProductPrice() { return productPrice; }
    public int getProductStock() { return productStock; }
    public String getProductStatus() { return productStatus; }
    public String getProductRemark() { return productRemark; }
}
