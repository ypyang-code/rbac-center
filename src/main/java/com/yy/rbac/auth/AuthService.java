package com.yy.rbac.auth;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yy.rbac.common.BusinessException;
import com.yy.rbac.security.TokenService;
import com.yy.rbac.user.SysUser;
import com.yy.rbac.user.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final int MAX_FAIL = 5;
    private static final Duration FAIL_WINDOW = Duration.ofMinutes(15);
    private static final String FAIL_KEY = "rbac:login:fail:";
    private static final String LOCK_KEY = "rbac:login:lock:";

    private final SysUserMapper userMapper;
    private final TokenService tokenService;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redis;

    public TokenService.TokenPair login(AuthDtos.LoginRequest request) {
        String failKey = FAIL_KEY + request.username();
        String lockKey = LOCK_KEY + request.username();
        if (Boolean.TRUE.equals(redis.hasKey(lockKey))) {
            Long ttl = redis.getExpire(lockKey);
            throw new BusinessException(429,
                    "失败次数过多，请 " + (ttl == null || ttl < 0 ? 900 : Math.max(ttl, 1)) + " 秒后再试");
        }
        SysUser user = userMapper.selectOne(
                Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, request.username()));
        // 用户不存在与密码错误返回同一提示，避免用户名枚举
        if (user == null || !passwordEncoder.matches(request.password(), user.getPassword())) {
            Long fails = redis.opsForValue().increment(failKey);
            redis.expire(failKey, FAIL_WINDOW);
            if (fails != null && fails >= MAX_FAIL) {
                redis.opsForValue().set(lockKey, "1", FAIL_WINDOW);
                redis.delete(failKey);
            }
            throw new BusinessException(401, "用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(403, "账号已被禁用");
        }
        redis.delete(failKey);
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getLastLoginAt, LocalDateTime.now()));
        return tokenService.issuePair(user.getId(), user.getUsername());
    }
}
