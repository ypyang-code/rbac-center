package com.yy.rbac.role;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class RoleDtos {

    private RoleDtos() {
    }

    public record CreateReq(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 64) String name,
            @Size(max = 255) String description,
            Integer status) {
    }

    public record UpdateReq(
            @NotBlank @Size(max = 64) String name,
            @Size(max = 255) String description,
            Integer status) {
    }

    public record Resp(Long id, String code, String name, String description,
                       Integer status, LocalDateTime createTime) {

        public static Resp of(SysRole role) {
            return new Resp(role.getId(), role.getCode(), role.getName(), role.getDescription(),
                    role.getStatus(), role.getCreateTime());
        }
    }

    public record AssignResourcesReq(@NotNull List<Long> resourceIds) {
    }
}
