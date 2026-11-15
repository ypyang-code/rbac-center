package com.yy.rbac.permission;

import com.yy.rbac.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.Set;

/**
 * 权限判定。
 * <p>当前版本每次请求实时查库（最直观、权限变更立即生效）；缓存版本会在 P1 后期接入，
 * 届时这里会变成“先查 Redis、未命中查库并回填”，面试时要能讲清楚为什么现在不缓存。
 */
@Service
@RequiredArgsConstructor
public class PermissionService {

    /** 内置超管账号，不挂任何角色，避免误删角色/改权限把自己锁死。 */
    public static final String SUPER_ADMIN_USERNAME = "admin";

    private final PermissionMapper permissionMapper;

    public boolean isSuperAdmin(LoginUser user) {
        return user != null && SUPER_ADMIN_USERNAME.equals(user.username());
    }

    public Set<String> codesOf(Long userId) {
        return Set.copyOf(permissionMapper.selectCodesByUserId(userId));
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
        if (!codesOf(user.id()).contains(code)) {
            throw new AccessDeniedException("无权限：" + code);
        }
    }
}
