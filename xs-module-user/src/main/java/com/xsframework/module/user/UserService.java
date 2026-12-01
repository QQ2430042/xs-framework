package com.xsframework.module.user;

import com.xsframework.api.audit.AuditPort;
import com.xsframework.api.audit.RecordAuditCommand;
import com.xsframework.api.user.CreateUserCommand;
import com.xsframework.api.user.UserPort;
import com.xsframework.api.user.UserView;
import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.Ids;
import com.xsframework.common.TenantContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(prefix = "xs.adapters.user", name = "mode", havingValue = "local", matchIfMissing = true)
public class UserService implements UserPort {

    private final UserRepository repository;
    private final ObjectProvider<AuditPort> auditPort;

    public UserService(UserRepository repository, ObjectProvider<AuditPort> auditPort) {
        this.repository = repository;
        this.auditPort = auditPort;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserView create(CreateUserCommand command) {
        UserEntity entity = UserEntity.create(Ids.businessCode("UC"), command.username(), command.displayName());
        UserEntity saved = repository.saveAndFlush(entity);
        UserView view = toView(saved);
        recordAudit("USER_CREATED", saved.getId(), saved.getUserCode(), "SUCCESS");
        return view;
    }

    private void recordAudit(String actionCode, String targetId, String actorCode, String outcome) {
        AuditPort port = auditPort.getIfAvailable();
        if (port == null) {
            return;
        }
        try {
            port.record(new RecordAuditCommand(
                    TenantContext.get(), null, actorCode, "SYSTEM", actionCode,
                    "USER", targetId, outcome, null, null));
        } catch (RuntimeException ignored) {
            // Audit is best-effort; never fail the business operation.
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserView getById(String userId) {
        return repository.findById(userId)
                .map(this::toView)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User not found"));
    }

    private UserView toView(UserEntity entity) {
        return new UserView(
                entity.getId(),
                entity.getTenantId(),
                entity.getUserCode(),
                entity.getUsername(),
                entity.getDisplayName()
        );
    }
}
