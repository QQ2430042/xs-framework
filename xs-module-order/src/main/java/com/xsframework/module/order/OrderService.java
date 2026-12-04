package com.xsframework.module.order;

import com.xsframework.api.audit.AuditPort;
import com.xsframework.api.audit.RecordAuditCommand;
import com.xsframework.api.customer.CustomerPort;
import com.xsframework.api.order.CreateOrderCommand;
import com.xsframework.api.order.OrderItemCommand;
import com.xsframework.api.order.OrderItemView;
import com.xsframework.api.order.OrderPort;
import com.xsframework.api.order.OrderView;
import com.xsframework.api.outbox.OutboxEvent;
import com.xsframework.api.outbox.OutboxPort;
import com.xsframework.api.product.ProductPort;
import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.Ids;
import com.xsframework.common.TenantContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * First real business domain. Proves the base is reusable: same BaseEntity/RLS template,
 * control-plane ports consumed through api-* only, and a single transaction across two tables.
 */
@Service
public class OrderService implements OrderPort {

    private static final String OD_CODE_PREFIX = "OD";
    private static final String OI_CODE_PREFIX = "OI";
    private static final int MONEY_SCALE = 2;

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ObjectProvider<AuditPort> auditPort;
    private final ObjectProvider<OutboxPort> outboxPort;
    private final ObjectProvider<CustomerPort> customerPort;
    private final boolean customerValidationEnabled;
    private final ObjectProvider<ProductPort> productPort;
    private final boolean productValidationEnabled;

    public OrderService(OrderRepository orderRepository,
                        OrderItemRepository orderItemRepository,
                        ObjectProvider<AuditPort> auditPort,
                        ObjectProvider<OutboxPort> outboxPort,
                        ObjectProvider<CustomerPort> customerPort,
                        @Value("${xs.customer.order-validation-enabled:true}") boolean customerValidationEnabled,
                        ObjectProvider<ProductPort> productPort,
                        @Value("${xs.product.order-validation-enabled:true}") boolean productValidationEnabled) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.auditPort = auditPort;
        this.outboxPort = outboxPort;
        this.customerPort = customerPort;
        this.customerValidationEnabled = customerValidationEnabled;
        this.productPort = productPort;
        this.productValidationEnabled = productValidationEnabled;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderView create(CreateOrderCommand command) {
        TenantContext.require();
        List<OrderItemCommand> commands = command.orderItems();
        if (commands == null || commands.isEmpty()) {
            throw new BusinessException(ErrorCode.ORDER_ITEMS_REQUIRED);
        }
        if (command.orderCustomerId() == null || command.orderCustomerId().isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "orderCustomerId is required");
        }
        // Cross-domain check via api-* only (ADR 0019): the order module never imports the
        // customer implementation. Opt-in via xs.customer.order-validation-enabled so an
        // order-only assembly or a legacy caller can run without the customer domain; when
        // enabled, a missing or disabled customer rejects the order.
        if (customerValidationEnabled) {
            CustomerPort customer = customerPort.getIfAvailable();
            if (customer != null) {
                customer.requireActiveCustomer(command.orderCustomerId());
            }
        }
        // Second cross-domain seam via api-* only (ADR 0020): when a product reference is
        // supplied, resolve it through ProductPort and reject an unknown or OFF_SALE product.
        // A blank orderProductId skips the check so legacy callers stay compatible. Gated by
        // xs.product.order-validation-enabled (default true), like the customer check.
        if (productValidationEnabled && command.orderProductId() != null
                && !command.orderProductId().isBlank()) {
            ProductPort product = productPort.getIfAvailable();
            if (product != null) {
                product.requireOnSaleProduct(command.orderProductId());
            }
        }

        List<PricedItem> pricedItems = new ArrayList<>();
        BigDecimal orderTotalAmount = BigDecimal.ZERO;
        for (OrderItemCommand item : commands) {
            if (item == null || item.productName() == null || item.productName().isBlank()) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "productName is required");
            }
            if (item.itemQuantity() <= 0) {
                throw new BusinessException(ErrorCode.ORDER_ITEM_QUANTITY_INVALID);
            }
            if (item.itemUnitPrice() == null || item.itemUnitPrice().signum() < 0) {
                throw new BusinessException(ErrorCode.ORDER_ITEM_PRICE_INVALID);
            }
            BigDecimal itemUnitPrice = item.itemUnitPrice().setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            BigDecimal itemLineAmount = itemUnitPrice
                    .multiply(BigDecimal.valueOf(item.itemQuantity()))
                    .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            pricedItems.add(new PricedItem(item.productName(), item.itemQuantity(),
                    itemUnitPrice, itemLineAmount));
            orderTotalAmount = orderTotalAmount.add(itemLineAmount);
        }

        OrderEntity savedOrder = orderRepository.saveAndFlush(OrderEntity.create(
                Ids.businessCode(OD_CODE_PREFIX), command.orderCustomerId(),
                orderTotalAmount.setScale(MONEY_SCALE, RoundingMode.HALF_UP), command.orderRemark()));

        List<OrderItemEntity> savedItems = new ArrayList<>();
        for (PricedItem priced : pricedItems) {
            savedItems.add(orderItemRepository.saveAndFlush(OrderItemEntity.create(
                    Ids.businessCode(OI_CODE_PREFIX), savedOrder.getId(), priced.productName(),
                    priced.itemQuantity(), priced.itemUnitPrice(), priced.itemLineAmount())));
        }

        recordAudit("ORDER_CREATED", savedOrder.getId(), savedOrder.getOrderCode(), "SUCCESS");
        stageEvent("ORDER_CREATED", savedOrder.getId(), savedOrder.getOrderCode(),
                savedOrder.getOrderStatus(), savedOrder.getOrderTotalAmount());
        return toOrderView(savedOrder, savedItems);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderView getById(String orderId) {
        TenantContext.require();
        OrderEntity order = requireOrder(orderId);
        return toOrderView(order, orderItemRepository.findByOrderId(orderId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderView> list() {
        TenantContext.require();
        return orderRepository.findAll().stream()
                .map(order -> toOrderView(order, orderItemRepository.findByOrderId(order.getId())))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderView pay(String orderId) {
        return transition(orderId, "PAID", "ORDER_PAID");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderView cancel(String orderId) {
        return transition(orderId, "CANCELLED", "ORDER_CANCELLED");
    }

    private OrderView transition(String orderId, String targetStatus, String actionCode) {
        TenantContext.require();
        OrderEntity order = requireOrder(orderId);
        if (!order.isCreated()) {
            throw new BusinessException(ErrorCode.ORDER_STATUS_CONFLICT);
        }
        order.markStatus(targetStatus);
        OrderEntity savedOrder = orderRepository.saveAndFlush(order);
        recordAudit(actionCode, savedOrder.getId(), savedOrder.getOrderCode(), "SUCCESS");
        stageEvent(actionCode, savedOrder.getId(), savedOrder.getOrderCode(),
                savedOrder.getOrderStatus(), savedOrder.getOrderTotalAmount());
        return toOrderView(savedOrder, orderItemRepository.findByOrderId(orderId));
    }

    private OrderEntity requireOrder(String orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Order not found"));
    }

    private void recordAudit(String actionCode, String targetId, String actorCode, String outcomeCode) {
        AuditPort port = auditPort.getIfAvailable();
        if (port == null) {
            return;
        }
        try {
            port.record(new RecordAuditCommand(
                    TenantContext.get(), null, actorCode, "SYSTEM", actionCode,
                    "ORDER", targetId, outcomeCode, null, null));
        } catch (RuntimeException ignored) {
            // Audit is best-effort; never fail the business operation.
        }
    }

    /**
     * Stages a domain event in the caller's transaction (ADR 0003). Unlike audit, this call
     * deliberately does NOT swallow failures: if the outbox row cannot be written, the business
     * transaction must roll back, otherwise the event would be silently lost.
     */
    private void stageEvent(String eventTypeCode, String orderId, String orderCode,
                            String orderStatus, BigDecimal orderTotalAmount) {
        OutboxPort port = outboxPort.getIfAvailable();
        if (port == null) {
            return;
        }
        String payload = "{\"orderId\":\"" + escapeJson(orderId)
                + "\",\"orderCode\":\"" + escapeJson(orderCode)
                + "\",\"orderStatus\":\"" + escapeJson(orderStatus)
                + "\",\"orderTotalAmount\":" + orderTotalAmount.toPlainString() + "}";
        port.append(new OutboxEvent(Ids.uuid(), TenantContext.require(), Instant.now(),
                eventTypeCode, "ORDER", orderId, payload));
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }

    private OrderView toOrderView(OrderEntity order, List<OrderItemEntity> items) {
        return new OrderView(
                order.getId(),
                order.getTenantId(),
                order.getOrderCode(),
                order.getOrderCustomerId(),
                order.getOrderTotalAmount(),
                order.getOrderStatus(),
                order.getOrderRemark(),
                items.stream().map(this::toItemView).toList());
    }

    private OrderItemView toItemView(OrderItemEntity item) {
        return new OrderItemView(
                item.getId(),
                item.getOrderItemCode(),
                item.getOrderId(),
                item.getProductName(),
                item.getItemQuantity(),
                item.getItemUnitPrice(),
                item.getItemLineAmount());
    }

    private record PricedItem(String productName, int itemQuantity,
                              BigDecimal itemUnitPrice, BigDecimal itemLineAmount) {
    }
}
