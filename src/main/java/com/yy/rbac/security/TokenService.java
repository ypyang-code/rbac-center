package com.yy.rbac.security;

import com.yy.rbac.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * 双 Token 的生命周期管理：
 * - refresh token 一次性使用，换发时删除旧 jti，旧 token 再出现即视为重放；
 * - 重放时 revokeAll：清空该用户所有 refresh token，强制全端重新登录；
 * - access token 通过黑名单（TTL = 剩余有效期）实现主动失效；
 * - tokenVersion 存在 Redis，踢人/改密时 +1，所有旧 token 立即失效；
 * - 在线用户用 Redis Set 维护，登录加入、登出/踢出移除。
 */
@Service
public class TokenService {

    private static final String REFRESH_KEY = "rbac:refresh:";
    private static final String USER_REFRESH_KEY = "rbac:user:refresh:";
    private static final String BLACKLIST_KEY = "rbac:blacklist:";
    private static final String VERSION_KEY = "rbac:user:ver:";
    private static final String ONLINE_KEY = "rbac:online:users";

    private final StringRedisTemplate redis;
    private final JwtService jwtService;
    private final Duration refreshTtl;
    private final long accessTtlSeconds;

    public TokenService(StringRedisTemplate redis,
                        JwtService jwtService,
                        @Value("${app.jwt.refresh-ttl}") Duration refreshTtl,
                        @Value("${app.jwt.access-ttl}") Duration accessTtl) {
        this.redis = redis;
        this.jwtService = jwtService;
        this.refreshTtl = refreshTtl;
        this.accessTtlSeconds = accessTtl.toSeconds();
    }

    public TokenPair issuePair(long userId, String username) {
        int version = currentVersion(userId);
        String access = jwtService.createAccessToken(userId, username, version);
        String refresh = jwtService.createRefreshToken(userId, username, version);
        JwtService.JwtPayload payload = jwtService.parse(refresh);
        redis.opsForValue().set(REFRESH_KEY + payload.jti(), String.valueOf(userId), refreshTtl);
        redis.opsForSet().add(USER_REFRESH_KEY + userId, payload.jti());
        redis.expire(USER_REFRESH_KEY + userId, refreshTtl);
        online(userId);
        return new TokenPair(access, refresh, accessTtlSeconds);
    }

    public TokenPair rotate(String refreshToken) {
        JwtService.JwtPayload payload = jwtService.parse(refreshToken);
        if (!"refresh".equals(payload.type())) {
            throw new BusinessException(401, "refresh token 类型错误");
        }
        if (payload.version() != currentVersion(payload.userId())) {
            throw new BusinessException(401, "登录状态已失效，请重新登录");
        }
        String key = REFRESH_KEY + payload.jti();
        if (!Boolean.TRUE.equals(redis.hasKey(key))) {
            revokeAll(payload.userId());
            throw new BusinessException(401, "refresh token 已失效，请重新登录");
        }
        redis.delete(key);
        redis.opsForSet().remove(USER_REFRESH_KEY + payload.userId(), payload.jti());
        return issuePair(payload.userId(), payload.username());
    }

    public void logout(String accessToken) {
        JwtService.JwtPayload payload = jwtService.parse(accessToken);
        blacklistAccess(accessToken);
        revokeAll(payload.userId());
        offline(payload.userId());
    }

    /**
     * 强制下线/改密：tokenVersion +1 使所有 access token 立即失效，同时清空 refresh token。
     */
    public void invalidateSessions(long userId) {
        bumpVersion(userId);
        revokeAll(userId);
        offline(userId);
    }

    public void revokeAll(long userId) {
        var jtis = redis.opsForSet().members(USER_REFRESH_KEY + userId);
        if (jtis != null) {
            jtis.forEach(jti -> redis.delete(REFRESH_KEY + jti));
        }
        redis.delete(USER_REFRESH_KEY + userId);
    }

    public void blacklistAccess(String accessToken) {
        JwtService.JwtPayload payload = jwtService.parse(accessToken);
        if (!"access".equals(payload.type())) {
            return;
        }
        long ttl = payload.expiresAt() - Instant.now().getEpochSecond();
        if (ttl > 0) {
            redis.opsForValue().set(BLACKLIST_KEY + payload.jti(), "1", Duration.ofSeconds(ttl));
        }
    }

    public boolean isBlacklisted(String jti) {
        return Boolean.TRUE.equals(redis.hasKey(BLACKLIST_KEY + jti));
    }

    public int currentVersion(long userId) {
        String raw = redis.opsForValue().get(VERSION_KEY + userId);
        return raw == null ? 0 : Integer.parseInt(raw);
    }

    public void bumpVersion(long userId) {
        redis.opsForValue().increment(VERSION_KEY + userId);
    }

    public void online(long userId) {
        redis.opsForSet().add(ONLINE_KEY, String.valueOf(userId));
    }

    public void offline(long userId) {
        redis.opsForSet().remove(ONLINE_KEY, String.valueOf(userId));
    }

    public List<Long> onlineUserIds() {
        var members = redis.opsForSet().members(ONLINE_KEY);
        if (members == null || members.isEmpty()) {
            return List.of();
        }
        return members.stream().map(Long::parseLong).toList();
    }

    public record TokenPair(String accessToken, String refreshToken, long expiresIn) {
    }
}
