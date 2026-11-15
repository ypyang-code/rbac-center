package com.yy.rbac.permission;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Redis 版权限缓存。
 * <p>几个刻意的选择：
 * <ul>
 *   <li>用 Set 而不是 String：权限码天然是集合，增删成员不用读改写整个 JSON。</li>
 *   <li>空结果写哨兵 {@code __EMPTY__}：防止“用户没角色”这种合法空集被当成未命中，每请求都打库。</li>
 *   <li>TTL 加随机抖动（25–35 分钟）：避免同一批用户同时过期、同时回源。</li>
 *   <li>全量失效用 SCAN 不用 KEYS：KEYS 在大 key 空间会阻塞 Redis 单线程。</li>
 *   <li>所有 Redis 异常都吞掉并返回未命中：缓存不可用时系统降级为查库，而不是整体 500。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisPermissionCache implements PermissionCache {

    private static final String KEY_PREFIX = "rbac:perm:user:";
    private static final String EMPTY_MARKER = "__EMPTY__";
    private static final Duration MIN_TTL = Duration.ofMinutes(25);
    private static final Duration MAX_TTL = Duration.ofMinutes(35);

    private final StringRedisTemplate redisTemplate;

    @Override
    public Optional<Set<String>> get(long userId) {
        try {
            Set<String> members = redisTemplate.opsForSet().members(key(userId));
            if (members == null || members.isEmpty()) {
                return Optional.empty();
            }
            if (members.contains(EMPTY_MARKER)) {
                return Optional.of(Set.of());
            }
            return Optional.of(Set.copyOf(members));
        } catch (RuntimeException e) {
            log.warn("读取权限缓存失败，降级查库: userId={}, cause={}", userId, e.toString());
            return Optional.empty();
        }
    }

    @Override
    public void put(long userId, Set<String> codes) {
        try {
            String key = key(userId);
            redisTemplate.delete(key);
            if (codes.isEmpty()) {
                redisTemplate.opsForSet().add(key, EMPTY_MARKER);
            } else {
                redisTemplate.opsForSet().add(key, codes.toArray(String[]::new));
            }
            redisTemplate.expire(key, randomTtl());
        } catch (RuntimeException e) {
            log.warn("写入权限缓存失败，忽略: userId={}, cause={}", userId, e.toString());
        }
    }

    @Override
    public void evict(long userId) {
        try {
            redisTemplate.delete(key(userId));
        } catch (RuntimeException e) {
            log.warn("删除权限缓存失败: userId={}, cause={}", userId, e.toString());
        }
    }

    @Override
    public void evictAll() {
        try {
            ScanOptions options = ScanOptions.scanOptions().match(KEY_PREFIX + "*").count(500).build();
            List<String> batch = new ArrayList<>(500);
            try (Cursor<String> cursor = redisTemplate.scan(options)) {
                while (cursor.hasNext()) {
                    batch.add(cursor.next());
                    if (batch.size() >= 500) {
                        redisTemplate.delete(batch);
                        batch.clear();
                    }
                }
            }
            if (!batch.isEmpty()) {
                redisTemplate.delete(batch);
            }
        } catch (RuntimeException e) {
            log.warn("全量失效权限缓存失败: cause={}", e.toString());
        }
    }

    private String key(long userId) {
        return KEY_PREFIX + userId;
    }

    private Duration randomTtl() {
        long seconds = ThreadLocalRandom.current().nextLong(MIN_TTL.toSeconds(), MAX_TTL.toSeconds() + 1);
        return Duration.ofSeconds(seconds);
    }
}
