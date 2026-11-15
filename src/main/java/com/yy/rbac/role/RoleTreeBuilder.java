package com.yy.rbac.role;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 邻接表转角色树。纯函数，不依赖数据库，便于单测。
 */
public final class RoleTreeBuilder {

    private RoleTreeBuilder() {
    }

    public static List<RoleDtos.TreeNode> build(List<SysRole> roles) {
        Map<Long, List<SysRole>> byParent = new HashMap<>();
        for (SysRole role : roles) {
            byParent.computeIfAbsent(role.getParentId(), key -> new ArrayList<>()).add(role);
        }
        return build(byParent, null);
    }

    private static List<RoleDtos.TreeNode> build(Map<Long, List<SysRole>> byParent, Long parentId) {
        return byParent.getOrDefault(parentId, List.of()).stream()
                .map(role -> RoleDtos.TreeNode.of(role, build(byParent, role.getId())))
                .toList();
    }
}
