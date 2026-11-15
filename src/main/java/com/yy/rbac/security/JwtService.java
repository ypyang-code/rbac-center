package com.yy.rbac.security;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yy.rbac.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 手写 HS256 JWT：header.payload.signature，payload 用 Base64Url(JSON)。
 * 不在 token 里放角色/权限，避免改权限后旧 token 继续生效。
 * payload 里放 ver（tokenVersion），用于“改密/踢人后全端失效”。
 */
@Component
public class JwtService {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();

    private final byte[] secret;
    private final Duration accessTtl;
    private final Duration refreshTtl;
    private final ObjectMapper mapper = new ObjectMapper();

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.access-ttl}") Duration accessTtl,
                      @Value("${app.jwt.refresh-ttl}") Duration refreshTtl) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalArgumentException("app.jwt.secret 至少需要 32 字节");
        }
        this.secret = bytes;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
    }

    public String createAccessToken(long userId, String username, int version) {
        return create(userId, username, version, "access", accessTtl);
    }

    public String createRefreshToken(long userId, String username, int version) {
        return create(userId, username, version, "refresh", refreshTtl);
    }

    public JwtPayload parse(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new BusinessException(401, "token 格式错误");
        }
        byte[] expected = B64.encodeToString(hmac(parts[0] + "." + parts[1])).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, parts[2].getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException(401, "token 签名错误");
        }
        Map<String, Object> claims;
        try {
            claims = mapper.readValue(B64D.decode(parts[1]), new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            throw new BusinessException(401, "token 解析失败");
        }
        long exp = ((Number) claims.get("exp")).longValue();
        if (Instant.now().getEpochSecond() >= exp) {
            throw new BusinessException(401, "token 已过期");
        }
        Object rawVersion = claims.get("ver");
        int version = rawVersion == null ? 0 : ((Number) rawVersion).intValue();
        return new JwtPayload(
                Long.parseLong((String) claims.get("sub")),
                (String) claims.get("username"),
                (String) claims.get("type"),
                (String) claims.get("jti"),
                version,
                exp);
    }

    private String create(long userId, String username, int version, String type, Duration ttl) {
        Instant now = Instant.now();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", String.valueOf(userId));
        claims.put("username", username);
        claims.put("ver", version);
        claims.put("type", type);
        claims.put("jti", UUID.randomUUID().toString().replace("-", ""));
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", now.plus(ttl).getEpochSecond());
        try {
            String header = B64.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
            String payload = B64.encodeToString(mapper.writeValueAsBytes(claims));
            return header + "." + payload + "." + B64.encodeToString(hmac(header + "." + payload));
        } catch (Exception e) {
            throw new IllegalStateException("签发 token 失败", e);
        }
    }

    private byte[] hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("签名失败", e);
        }
    }

    public record JwtPayload(long userId, String username, String type, String jti, int version, long expiresAt) {
    }
}
