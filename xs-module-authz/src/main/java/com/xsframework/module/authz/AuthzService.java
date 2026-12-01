package com.xsframework.module.authz;

import com.xsframework.api.authz.AuthzPort;
import com.xsframework.api.authz.BindPermissionCommand;
import com.xsframework.api.authz.BindUserRoleCommand;
import com.xsframework.api.authz.CreatePermissionPointCommand;
import com.xsframework.api.authz.CreateRoleCommand;
import com.xsframework.api.authz.PermissionPointView;
import com.xsframework.api.authz.RolePermissionView;
import com.xsframework.api.authz.RoleView;
import com.xsframework.api.authz.UserRoleView;
import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.Ids;
import com.xsframework.common.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuthzService implements AuthzPort {

    private static final String PP_CODE_PREFIX = "PP";
    private static final String RO_CODE_PREFIX = "RO";
    private static final String RP_CODE_PREFIX = "RP";
    private static final String UR_CODE_PREFIX = "UR";

    private final PermissionPointRepository permissionPointRepository;
    private final RoleRepository roleRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final UserRoleRepository userRoleRepository;

    public AuthzService(PermissionPointRepository permissionPointRepository,
                        RoleRepository roleRepository,
                        RolePermissionRepository rolePermissionRepository,
                        UserRoleRepository userRoleRepository) {
        this.permissionPointRepository = permissionPointRepository;
        this.roleRepository = roleRepository;
        this.rolePermissionRepository = rolePermissionRepository;
        this.userRoleRepository = userRoleRepository;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PermissionPointView createPermissionPoint(CreatePermissionPointCommand command) {
        if (permissionPointRepository.findByPermissionKey(command.permissionKey()).isPresent()) {
            throw new BusinessException(ErrorCode.PERMISSION_KEY_EXISTS);
        }
        PermissionPointEntity entity = PermissionPointEntity.create(
                Ids.businessCode(PP_CODE_PREFIX), command.permissionKey(), command.permissionDesc());
        return toPermissionView(permissionPointRepository.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PermissionPointView> listPermissionPoints() {
        return permissionPointRepository.findAllByPermissionStatus("ACTIVE").stream()
                .map(this::toPermissionView).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoleView createRole(CreateRoleCommand command) {
        TenantContext.require();
        RoleEntity entity = RoleEntity.create(Ids.businessCode(RO_CODE_PREFIX), command.roleName());
        return toRoleView(roleRepository.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public List<RoleView> listRoles() {
        TenantContext.require();
        return roleRepository.findAllByRoleStatus("ACTIVE").stream().map(this::toRoleView).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RolePermissionView bindPermission(BindPermissionCommand command) {
        TenantContext.require();
        RoleEntity role = roleRepository.findById(command.roleId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ROLE_NOT_FOUND));
        PermissionPointEntity point = permissionPointRepository.findById(command.permissionPointId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PERMISSION_POINT_NOT_FOUND));
        RolePermissionEntity entity = RolePermissionEntity.create(
                Ids.businessCode(RP_CODE_PREFIX), role.getId(), point.getId());
        return toRolePermissionView(rolePermissionRepository.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public List<RolePermissionView> listRolePermissions(String roleId) {
        TenantContext.require();
        return rolePermissionRepository.findByRoleId(roleId).stream()
                .map(this::toRolePermissionView).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserRoleView bindUserRole(BindUserRoleCommand command) {
        TenantContext.require();
        RoleEntity role = roleRepository.findById(command.roleId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ROLE_NOT_FOUND));
        UserRoleEntity entity = UserRoleEntity.create(
                Ids.businessCode(UR_CODE_PREFIX), command.userId(), role.getId());
        return toUserRoleView(userRoleRepository.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserRoleView> listUserRoles(String userId) {
        TenantContext.require();
        return userRoleRepository.findByUserId(userId).stream().map(this::toUserRoleView).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPermission(String userId, String tenantId, String permissionKey) {
        // All bound entities carry @TenantId; align the thread context with the verified claim
        // so Hibernate's tenant filter restricts the query to the right tenant.
        return TenantContext.call(tenantId,
                () -> rolePermissionRepository.countPermission(userId, permissionKey) > 0);
    }

    private PermissionPointView toPermissionView(PermissionPointEntity e) {
        return new PermissionPointView(e.getId(), e.getPermissionPointCode(), e.getPermissionKey(),
                e.getPermissionDesc(), e.getPermissionStatus());
    }

    private RoleView toRoleView(RoleEntity e) {
        return new RoleView(e.getId(), e.getRoleCode(), e.getTenantId(), e.getRoleName(), e.getRoleStatus());
    }

    private RolePermissionView toRolePermissionView(RolePermissionEntity e) {
        return new RolePermissionView(e.getId(), e.getRolePermissionCode(), e.getRoleId(), e.getPermissionPointId());
    }

    private UserRoleView toUserRoleView(UserRoleEntity e) {
        return new UserRoleView(e.getId(), e.getUserRoleCode(), e.getUserId(), e.getRoleId());
    }
}
