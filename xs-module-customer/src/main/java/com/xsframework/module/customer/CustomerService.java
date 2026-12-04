package com.xsframework.module.customer;

import com.xsframework.api.audit.AuditPort;
import com.xsframework.api.audit.RecordAuditCommand;
import com.xsframework.api.customer.CustomerLevel;
import com.xsframework.api.customer.CustomerPort;
import com.xsframework.api.customer.CustomerView;
import com.xsframework.api.customer.CreateCustomerCommand;
import com.xsframework.api.outbox.OutboxEvent;
import com.xsframework.api.outbox.OutboxPort;
import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.Ids;
import com.xsframework.common.TenantContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Customer business domain. Proves the api-* seam is reusable by a second business slice:
 * same BaseEntity/RLS template, control-plane ports consumed through api-* only, and a
 * cross-domain lookup (requireActiveCustomer) used by order placement (ADR 0019).
 */
@Service
public class CustomerService implements CustomerPort {

    private static final String CU_CODE_PREFIX = "CU";
    private static final String CUSTOMER_TARGET_TYPE = "CUSTOMER";

    private final CustomerRepository customerRepository;
    private final ObjectProvider<AuditPort> auditPort;
    private final ObjectProvider<OutboxPort> outboxPort;

    public CustomerService(CustomerRepository customerRepository,
                           ObjectProvider<AuditPort> auditPort,
                           ObjectProvider<OutboxPort> outboxPort) {
        this.customerRepository = customerRepository;
        this.auditPort = auditPort;
        this.outboxPort = outboxPort;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerView create(CreateCustomerCommand command) {
        TenantContext.require();
        if (command.customerName() == null || command.customerName().isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "customerName is required");
        }
        String level = command.customerLevel() == null || command.customerLevel().isBlank()
                ? CustomerLevel.NORMAL : command.customerLevel();
        if (!CustomerLevel.isSupported(level)) {
            throw new BusinessException(ErrorCode.CUSTOMER_LEVEL_INVALID);
        }

        CustomerEntity saved = customerRepository.saveAndFlush(CustomerEntity.create(
                Ids.businessCode(CU_CODE_PREFIX), command.customerName(), level,
                command.customerPhone(), command.customerEmail(), command.customerRemark()));

        recordAudit("CUSTOMER_CREATED", saved.getId(), saved.getCustomerCode(), "SUCCESS");
        stageEvent("CUSTOMER_CREATED", saved.getId(), saved.getCustomerCode(),
                saved.getCustomerStatus(), saved.getCustomerLevel());
        return toView(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerView getById(String customerId) {
        TenantContext.require();
        return toView(requireCustomer(customerId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<CustomerView> list() {
        TenantContext.require();
        return customerRepository.findAll().stream().map(this::toView).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerView activate(String customerId) {
        return changeStatus(customerId, CustomerEntity.STATUS_ACTIVE, "CUSTOMER_ACTIVATED");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerView disable(String customerId) {
        return changeStatus(customerId, CustomerEntity.STATUS_DISABLED, "CUSTOMER_DISABLED");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerView changeLevel(String customerId, String customerLevel) {
        TenantContext.require();
        if (!CustomerLevel.isSupported(customerLevel)) {
            throw new BusinessException(ErrorCode.CUSTOMER_LEVEL_INVALID);
        }
        CustomerEntity customer = requireCustomer(customerId);
        customer.changeLevel(customerLevel);
        CustomerEntity saved = customerRepository.saveAndFlush(customer);
        recordAudit("CUSTOMER_LEVEL_CHANGED", saved.getId(), saved.getCustomerCode(), "SUCCESS");
        stageEvent("CUSTOMER_LEVEL_CHANGED", saved.getId(), saved.getCustomerCode(),
                saved.getCustomerStatus(), saved.getCustomerLevel());
        return toView(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerView requireActiveCustomer(String customerId) {
        TenantContext.require();
        CustomerEntity customer = requireCustomer(customerId);
        if (!customer.isActive()) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_ACTIVE);
        }
        return toView(customer);
    }

    private CustomerView changeStatus(String customerId, String targetStatus, String actionCode) {
        TenantContext.require();
        CustomerEntity customer = requireCustomer(customerId);
        customer.markStatus(targetStatus);
        CustomerEntity saved = customerRepository.saveAndFlush(customer);
        recordAudit(actionCode, saved.getId(), saved.getCustomerCode(), "SUCCESS");
        stageEvent(actionCode, saved.getId(), saved.getCustomerCode(),
                saved.getCustomerStatus(), saved.getCustomerLevel());
        return toView(saved);
    }

    private CustomerEntity requireCustomer(String customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Customer not found"));
    }

    private void recordAudit(String actionCode, String targetId, String actorCode, String outcomeCode) {
        AuditPort port = auditPort.getIfAvailable();
        if (port == null) {
            return;
        }
        try {
            port.record(new RecordAuditCommand(
                    TenantContext.get(), null, actorCode, "SYSTEM", actionCode,
                    CUSTOMER_TARGET_TYPE, targetId, outcomeCode, null, null));
        } catch (RuntimeException ignored) {
            // Audit is best-effort; never fail the business operation.
        }
    }

    /**
     * Stages a domain event in the caller's transaction (ADR 0003). Unlike audit, this call
     * deliberately does NOT swallow failures: if the outbox row cannot be written, the business
     * transaction must roll back, otherwise the event would be silently lost.
     */
    private void stageEvent(String eventTypeCode, String customerId, String customerCode,
                            String customerStatus, String customerLevel) {
        OutboxPort port = outboxPort.getIfAvailable();
        if (port == null) {
            return;
        }
        String payload = "{\"customerId\":\"" + escapeJson(customerId)
                + "\",\"customerCode\":\"" + escapeJson(customerCode)
                + "\",\"customerStatus\":\"" + escapeJson(customerStatus)
                + "\",\"customerLevel\":\"" + escapeJson(customerLevel) + "\"}";
        port.append(new OutboxEvent(Ids.uuid(), TenantContext.require(), Instant.now(),
                eventTypeCode, CUSTOMER_TARGET_TYPE, customerId, payload));
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }

    private CustomerView toView(CustomerEntity customer) {
        return new CustomerView(
                customer.getId(),
                customer.getTenantId(),
                customer.getCustomerCode(),
                customer.getCustomerName(),
                customer.getCustomerLevel(),
                customer.getCustomerStatus(),
                customer.getCustomerPhone(),
                customer.getCustomerEmail(),
                customer.getCustomerRemark());
    }
}
