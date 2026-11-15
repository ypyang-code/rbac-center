package com.yy.rbac.permission;

import com.yy.rbac.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongFunction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 用内存替身验证 Cache-Aside 的五条路径：超管、命中、未命中回填、空结果缓存、Redis 故障降级。
 */
class PermissionServiceTest {

    /** 可模拟“Redis 挂了”的内存缓存：down=true 时 get 永远未命中、put 不生效。 */
    static class FakeCache implements PermissionCache {

        final Map<Long, Set<String>> store = new HashMap<>();
        boolean down;

        @Override
        public Optional<Set<String>> get(long userId) {
            return down ? Optional.empty() : Optional.ofNullable(store.get(userId));
        }

        @Override
        public void put(long userId, Set<String> codes) {
            if (!down) {
                store.put(userId, codes);
            }
        }

        @Override
        public void evict(long userId) {
            store.remove(userId);
        }

        @Override
        public void evictAll() {
            store.clear();
        }
    }

    /** PermissionMapper 有两个方法，不能用 lambda，这里用最小实现。 */
    static class FakeMapper implements PermissionMapper {

        private final LongFunction<List<String>> codes;

        FakeMapper(LongFunction<List<String>> codes) {
            this.codes = codes;
        }

        @Override
        public List<String> selectCodesByUserId(Long userId) {
            return codes.apply(userId);
        }

        @Override
        public List<Long> selectUserIdsByRoleId(Long roleId) {
            throw new UnsupportedOperationException("本测试不涉及按角色查用户");
        }
    }

    private final FakeCache cache = new FakeCache();

    private PermissionService serviceWith(PermissionMapper mapper) {
        return new PermissionService(mapper, cache);
    }

    @Test
    void superAdminBypassesPermissionCheck() {
        FakeMapper mustNotBeCalled = new FakeMapper(userId -> {
            throw new AssertionError("超管不应查库");
        });

        assertThatCode(() -> serviceWith(mustNotBeCalled).assertAllowed(new LoginUser(1L, "admin"), "anything"))
                .doesNotThrowAnyException();
    }

    @Test
    void allowsWhenCacheHits() {
        cache.put(2L, Set.of("system:role:list"));
        FakeMapper mustNotBeCalled = new FakeMapper(userId -> {
            throw new AssertionError("命中缓存不应查库");
        });

        assertThatCode(() -> serviceWith(mustNotBeCalled).assertAllowed(new LoginUser(2L, "viewer"), "system:role:list"))
                .doesNotThrowAnyException();
    }

    @Test
    void onMissLoadsFromDbAndBackfillsCache() {
        AtomicInteger calls = new AtomicInteger();
        FakeMapper mapper = new FakeMapper(userId -> {
            calls.incrementAndGet();
            return List.of("system:role:list");
        });
        PermissionService service = serviceWith(mapper);

        assertThatCode(() -> service.assertAllowed(new LoginUser(3L, "viewer"), "system:role:list"))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.assertAllowed(new LoginUser(3L, "viewer"), "system:role:list"))
                .doesNotThrowAnyException();

        assertThat(calls.get()).isEqualTo(1);
        assertThat(cache.store.get(3L)).containsExactly("system:role:list");
    }

    @Test
    void cachesEmptyPermissionSetToAvoidPenetration() {
        AtomicInteger calls = new AtomicInteger();
        FakeMapper mapper = new FakeMapper(userId -> {
            calls.incrementAndGet();
            return List.of();
        });
        PermissionService service = serviceWith(mapper);

        assertThatThrownBy(() -> service.assertAllowed(new LoginUser(4L, "nobody"), "system:role:list"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.assertAllowed(new LoginUser(4L, "nobody"), "system:role:list"))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(calls.get()).isEqualTo(1);
        assertThat(cache.store.get(4L)).isEmpty();
    }

    @Test
    void degradesToDbWhenRedisIsDown() {
        cache.down = true;
        FakeMapper mapper = new FakeMapper(userId -> List.of("system:role:list"));

        assertThatCode(() -> serviceWith(mapper).assertAllowed(new LoginUser(5L, "viewer"), "system:role:list"))
                .doesNotThrowAnyException();
    }

    @Test
    void deniesAnonymousUser() {
        FakeMapper mustNotBeCalled = new FakeMapper(userId -> {
            throw new AssertionError("匿名用户不应查库");
        });

        assertThatThrownBy(() -> serviceWith(mustNotBeCalled).assertAllowed(null, "system:role:list"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("未登录");
    }
}
