package com.yy.rbac.permission;

import com.yy.rbac.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * 统一鉴权切面：拦截所有打了 {@link RequiresPermission} 的方法，先校验再放行。
 * <p>切点用 {@code @annotation} 而不是包路径，避免新增接口时漏配；权限编码写在注解里，接口与权限一一对应。
 */
@Aspect
@Component
@RequiredArgsConstructor
public class PermissionAspect {

    private final PermissionService permissionService;

    @Around("@annotation(requiresPermission)")
    public Object check(ProceedingJoinPoint joinPoint, RequiresPermission requiresPermission) throws Throwable {
        permissionService.assertAllowed(currentUser(), requiresPermission.value());
        return joinPoint.proceed();
    }

    private LoginUser currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser loginUser) {
            return loginUser;
        }
        return null;
    }
}
