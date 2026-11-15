package com.yy.rbac.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class UserDtos {

    private UserDtos() {
    }

    public record CreateReq(
            @NotBlank @Size(min = 3, max = 64) String username,
            @NotBlank @Size(min = 6, max = 64) String password,
            @Size(max = 64) String nickname,
            Integer status) {
    }

    public record UpdateReq(
            @Size(max = 64) String nickname,
            Integer status) {
    }

    public record PasswordReq(@NotBlank @Size(min = 6, max = 64) String password) {
    }

    public record AssignRolesReq(@NotNull List<Long> roleIds) {
    }

    public record Resp(Long id, String username, String nickname, Integer status,
                       LocalDateTime lastLoginAt, LocalDateTime createTime) {

        public static Resp of(SysUser user) {
            return new Resp(user.getId(), user.getUsername(), user.getNickname(),
                    user.getStatus(), user.getLastLoginAt(), user.getCreateTime());
        }
    }

    public record OnlineResp(Long id, String username, String nickname, LocalDateTime lastLoginAt) {

        public static OnlineResp of(SysUser user) {
            return new OnlineResp(user.getId(), user.getUsername(), user.getNickname(), user.getLastLoginAt());
        }
    }
}
