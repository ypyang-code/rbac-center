package com.yy.rbac.permission;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标注在 Controller 方法上，声明访问该接口需要的资源编码，例如 {@code system:user:list}。
 * <p>由 {@link PermissionAspect} 在方法执行前校验；没有该权限时抛 {@code AccessDeniedException}，最终返回 403。
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {

    /** 资源编码，必须与 sys_resource.code 一致。 */
    String value();
}
