package com.yy.rbac.security;

import com.yy.rbac.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * 双 Token 的生命周期管理：
 * - refresh token 一次性使用，换发时删除旧 jti，旧 token 再出现即视为重放；
 * - 重放时 revokeAll：清空该用户所有 refresh token，强制全端重新登录；
 * - access token 通过黑名单（TTL = 剩余有效期）实现主动失效。
 */
@Service
public class TokenService {

    private static final String REFRESH_KEY = "rbac:refresh:";
    private static final String USER_REFRESH_KEY = "rbac:user:refresh:";
    private static final String BLACKLIST_KEY = "rbac:blacklist:";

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
        String access = jwtService.createAccessToken(userId, username);
        String refresh = jwtService.createRefreshToken(userId, username);
        JwtService.JwtPayload payload = jwtService.parse(refresh);
        redis.opsForValue().set(REFRESH_KEY + payload.jti(), String.valueOf(userId), refreshTtl);
        redis.opsForSet().add(USER_REFRESH_KEY + userId, payload.jti());
        redis.expire(USER_REFRESH_KEY + userId, refreshTtl);
        return new TokenPair(access, refresh, accessTtlSeconds);
    }

    public TokenPair rotate(String refreshToken) {
        JwtService.JwtPayload payload = jwtService.parse(refreshToken);
        if (!"refresh".equals(payload.type())) {
            throw new BusinessException(401, "refresh token 类型错误");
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

    public record TokenPair(String accessToken, String refreshToken, long expiresIn) {
    }
}
