package com.yy.rbac.resource;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class ResourceDtos {

    private ResourceDtos() {
    }

    public record CreateReq(
            Long parentId,
            @NotBlank @Size(max = 128) String code,
            @NotBlank @Size(max = 64) String name,
            @Min(1) @Max(3) Integer type,
            @Size(max = 255) String path,
            @Size(max = 16) String method,
            Integer sort,
            Integer status) {
    }

    public record UpdateReq(
            Long parentId,
            @NotBlank @Size(max = 64) String name,
            @Min(1) @Max(3) Integer type,
            @Size(max = 255) String path,
            @Size(max = 16) String method,
            Integer sort,
            Integer status) {
    }

    public record Resp(Long id, Long parentId, String code, String name, Integer type,
                       String path, String method, Integer sort, Integer status,
                       LocalDateTime createTime) {

        public static Resp of(SysResource resource) {
            return new Resp(resource.getId(), resource.getParentId(), resource.getCode(),
                    resource.getName(), resource.getType(), resource.getPath(), resource.getMethod(),
                    resource.getSort(), resource.getStatus(), resource.getCreateTime());
        }
    }

    public record TreeNode(Long id, String code, String name, Integer type, String path,
                           String method, Integer sort, Integer status, List<TreeNode> children) {
    }
}
