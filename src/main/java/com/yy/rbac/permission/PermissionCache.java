package com.yy.rbac.permission;

import java.util.Optional;
import java.util.Set;

/**
 * 用户权限码缓存。实现类负责把 Redis 故障降级为“缓存未命中”，调用方永远可以回落到数据库。
 * <p>用接口而不是直接依赖 Redis 实现，一是方便单测替身，二是以后换 Caffeine/多级缓存不动业务代码。
 */
public interface PermissionCache {

    /** 命中返回权限集合；未命中返回 {@link Optional#empty()}；Redis 故障也返回 empty（降级）。 */
    Optional<Set<String>> get(long userId);

    void put(long userId, Set<String> codes);

    void evict(long userId);

    /** 资源编码变更时使用：权限码是全局的，无法精确知道影响谁，只能全量失效。 */
    void evictAll();
}
