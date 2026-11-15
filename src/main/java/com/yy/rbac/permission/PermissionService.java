package com.yy.rbac.permission;

import com.yy.rbac.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.Set;

/**
 * 权限判定：先查缓存，未命中查库并回填；Redis 故障时由 {@link PermissionCache} 降级为未命中。
 */
@Service
@RequiredArgsConstructor
public class PermissionService {

    /** 内置超管账号，不挂任何角色，避免误删角色/改权限把自己锁死。 */
    public static final String SUPER_ADMIN_USERNAME = "admin";

    private final PermissionMapper permissionMapper;
    private final PermissionCache permissionCache;

    public boolean isSuperAdmin(LoginUser user) {
        return user != null && SUPER_ADMIN_USERNAME.equals(user.username());
    }

    public Set<String> permissionsOf(long userId) {
        Optional<Set<String>> cached = permissionCache.get(userId);
        if (cached.isPresent()) {
            return cached.get();
        }
        Set<String> codes = Set.copyOf(permissionMapper.selectCodesByUserId(userId));
        permissionCache.put(userId, codes);
        return codes;
    }

    /**
     * 校验用户是否拥有指定资源编码；不通过时抛 {@link AccessDeniedException}，由全局异常处理器转 403。
     */
    public void assertAllowed(LoginUser user, String code) {
        if (user == null) {
            throw new AccessDeniedException("未登录");
        }
        if (isSuperAdmin(user)) {
            return;
        }
        if (!permissionsOf(user.id()).contains(code)) {
            throw new AccessDeniedException("无权限：" + code);
        }
    }
}
