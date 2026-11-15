package com.yy.rbac.permission;

import com.yy.rbac.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 用 lambda 实现 PermissionMapper 作为测试替身：不依赖 Mockito 的字节码增强，
 * 在受限环境（无法 self-attach JVM agent）里也能跑。
 */
class PermissionServiceTest {

    private static PermissionService serviceReturning(List<String> codes) {
        PermissionMapper mapper = userId -> codes;
        return new PermissionService(mapper);
    }

    @Test
    void superAdminBypassesPermissionCheck() {
        PermissionMapper mustNotBeCalled = userId -> {
            throw new AssertionError("超管不应查库");
        };
        PermissionService service = new PermissionService(mustNotBeCalled);

        assertThatCode(() -> service.assertAllowed(new LoginUser(1L, "admin"), "anything:at:all"))
                .doesNotThrowAnyException();
    }

    @Test
    void allowsWhenUserHasTheCode() {
        PermissionService service = serviceReturning(List.of("system:role:list"));

        assertThatCode(() -> service.assertAllowed(new LoginUser(2L, "viewer"), "system:role:list"))
                .doesNotThrowAnyException();
    }

    @Test
    void deniesWhenUserLacksTheCode() {
        PermissionService service = serviceReturning(List.of("system:role:list"));

        assertThatThrownBy(() -> service.assertAllowed(new LoginUser(2L, "viewer"), "system:user:list"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("system:user:list");
    }

    @Test
    void deniesAnonymousUser() {
        PermissionMapper mustNotBeCalled = userId -> {
            throw new AssertionError("匿名用户不应查库");
        };
        PermissionService service = new PermissionService(mustNotBeCalled);

        assertThatThrownBy(() -> service.assertAllowed(null, "system:role:list"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("未登录");
    }
}
