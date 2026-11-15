package com.yy.rbac.auth;

import com.yy.rbac.common.BusinessException;
import com.yy.rbac.common.Result;
import com.yy.rbac.security.LoginUser;
import com.yy.rbac.security.TokenService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthService authService;
    private final TokenService tokenService;

    @PostMapping("/login")
    public Result<AuthDtos.TokenResponse> login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        return Result.ok(toResponse(authService.login(request)));
    }

    @PostMapping("/refresh")
    public Result<AuthDtos.TokenResponse> refresh(@Valid @RequestBody AuthDtos.RefreshRequest request) {
        return Result.ok(toResponse(tokenService.rotate(request.refreshToken())));
    }

    @PostMapping("/logout")
    public Result<Void> logout(@RequestHeader("Authorization") String authorization) {
        if (authorization.startsWith(BEARER_PREFIX)) {
            try {
                tokenService.logout(authorization.substring(BEARER_PREFIX.length()));
            } catch (BusinessException ignored) {
                // token 已过期/格式错误时登出仍返回成功，避免前端卡在登录态
            }
        }
        return Result.ok();
    }

    @GetMapping("/me")
    public Result<AuthDtos.MeResponse> me(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(new AuthDtos.MeResponse(user.id(), user.username()));
    }

    private AuthDtos.TokenResponse toResponse(TokenService.TokenPair pair) {
        return new AuthDtos.TokenResponse(pair.accessToken(), pair.refreshToken(), "Bearer", pair.expiresIn());
    }
}
