package com.xsframework.module.product;

import com.xsframework.api.audit.AuditPort;
import com.xsframework.api.audit.RecordAuditCommand;
import com.xsframework.api.outbox.OutboxEvent;
import com.xsframework.api.outbox.OutboxPort;
import com.xsframework.api.product.CreateProductCommand;
import com.xsframework.api.product.ProductPort;
import com.xsframework.api.product.ProductStatus;
import com.xsframework.api.product.ProductView;
import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.Ids;
import com.xsframework.common.TenantContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

/**
 * Product business domain (ADR 0020). Third reusable slice after order and customer: same
 * BaseEntity/RLS template, control-plane ports consumed through api-* only, and a cross-domain
 * lookup (requireOnSaleProduct) used by order placement.
 */
@Service
public class ProductService implements ProductPort {

    private static final String PD_CODE_PREFIX = "PD";
    private static final String PRODUCT_TARGET_TYPE = "PRODUCT";
    private static final int MONEY_SCALE = 2;

    private final ProductRepository productRepository;
    private final ObjectProvider<AuditPort> auditPort;
    private final ObjectProvider<OutboxPort> outboxPort;

    public ProductService(ProductRepository productRepository,
                          ObjectProvider<AuditPort> auditPort,
                          ObjectProvider<OutboxPort> outboxPort) {
        this.productRepository = productRepository;
        this.auditPort = auditPort;
        this.outboxPort = outboxPort;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProductView create(CreateProductCommand command) {
        TenantContext.require();
        if (command.productName() == null || command.productName().isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "productName is required");
        }
        BigDecimal price = normalizePrice(command.productPrice());
        if (command.productStock() < 0) {
            throw new BusinessException(ErrorCode.PRODUCT_STOCK_INVALID);
        }

        ProductEntity saved = productRepository.saveAndFlush(ProductEntity.create(
                Ids.businessCode(PD_CODE_PREFIX), command.productName(), command.productCategory(),
                price, command.productStock(), command.productRemark()));

        recordAudit("PRODUCT_CREATED", saved.getId(), saved.getProductCode(), "SUCCESS");
        stageEvent("PRODUCT_CREATED", saved.getId(), saved.getProductCode(),
                saved.getProductStatus(), saved.getProductPrice());
        return toView(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductView getById(String productId) {
        TenantContext.require();
        return toView(requireProduct(productId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductView> list() {
        TenantContext.require();
        return productRepository.findAll().stream().map(this::toView).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProductView onSale(String productId) {
        TenantContext.require();
        ProductEntity product = requireProduct(productId);
        if (!ProductStatus.DRAFT.equals(product.getProductStatus())
                && !ProductStatus.OFF_SALE.equals(product.getProductStatus())) {
            throw new BusinessException(ErrorCode.PRODUCT_STATUS_CONFLICT);
        }
        product.markStatus(ProductStatus.ON_SALE);
        return saveAndPublish(product, "PRODUCT_ON_SALE");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProductView offSale(String productId) {
        TenantContext.require();
        ProductEntity product = requireProduct(productId);
        if (!ProductStatus.ON_SALE.equals(product.getProductStatus())) {
            throw new BusinessException(ErrorCode.PRODUCT_STATUS_CONFLICT);
        }
        product.markStatus(ProductStatus.OFF_SALE);
        return saveAndPublish(product, "PRODUCT_OFF_SALE");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProductView changePrice(String productId, BigDecimal productPrice) {
        TenantContext.require();
        ProductEntity product = requireProduct(productId);
        product.changePrice(normalizePrice(productPrice));
        return saveAndPublish(product, "PRODUCT_PRICE_CHANGED");
    }

    @Override
    @Transactional(readOnly = true)
    public ProductView requireOnSaleProduct(String productId) {
        TenantContext.require();
        ProductEntity product = requireProduct(productId);
        if (!product.isOnSale()) {
            throw new BusinessException(ErrorCode.PRODUCT_NOT_ON_SALE);
        }
        return toView(product);
    }

    private ProductView saveAndPublish(ProductEntity product, String actionCode) {
        ProductEntity saved = productRepository.saveAndFlush(product);
        recordAudit(actionCode, saved.getId(), saved.getProductCode(), "SUCCESS");
        stageEvent(actionCode, saved.getId(), saved.getProductCode(),
                saved.getProductStatus(), saved.getProductPrice());
        return toView(saved);
    }

    private BigDecimal normalizePrice(BigDecimal value) {
        if (value == null || value.signum() < 0) {
            throw new BusinessException(ErrorCode.PRODUCT_PRICE_INVALID);
        }
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private ProductEntity requireProduct(String productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Product not found"));
    }

    private void recordAudit(String actionCode, String targetId, String actorCode, String outcomeCode) {
        AuditPort port = auditPort.getIfAvailable();
        if (port == null) {
            return;
        }
        try {
            port.record(new RecordAuditCommand(
                    TenantContext.get(), null, actorCode, "SYSTEM", actionCode,
                    PRODUCT_TARGET_TYPE, targetId, outcomeCode, null, null));
        } catch (RuntimeException ignored) {
            // Audit is best-effort; never fail the business operation.
        }
    }

    /**
     * Stages a domain event in the caller's transaction (ADR 0003). Unlike audit, a failure here
     * deliberately rolls back the business transaction so the event is never silently lost.
     */
    private void stageEvent(String eventTypeCode, String productId, String productCode,
                            String productStatus, BigDecimal productPrice) {
        OutboxPort port = outboxPort.getIfAvailable();
        if (port == null) {
            return;
        }
        String payload = "{\"productId\":\"" + escapeJson(productId)
                + "\",\"productCode\":\"" + escapeJson(productCode)
                + "\",\"productStatus\":\"" + escapeJson(productStatus)
                + "\",\"productPrice\":" + productPrice.toPlainString() + "}";
        port.append(new OutboxEvent(Ids.uuid(), TenantContext.require(), Instant.now(),
                eventTypeCode, PRODUCT_TARGET_TYPE, productId, payload));
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }

    private ProductView toView(ProductEntity product) {
        return new ProductView(
                product.getId(),
                product.getTenantId(),
                product.getProductCode(),
                product.getProductName(),
                product.getProductCategory(),
                product.getProductPrice(),
                product.getProductStock(),
                product.getProductStatus(),
                product.getProductRemark());
    }
}
