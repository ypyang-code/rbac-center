package com.yy.rbac.role;

import com.yy.rbac.common.BusinessException;

import java.util.function.Function;

/**
 * RBAC1 单继承的层级校验：父角色必须存在、不能是自身、不能成环、层级不超过上限。
 * 抽成纯函数，便于单测；parentLookup 传 null 表示父角色不存在。
 */
public final class RoleHierarchy {

    public static final int MAX_DEPTH = 10;

    private RoleHierarchy() {
    }

    public static void validateParent(Long parentId, Long selfId, Function<Long, Long> parentLookup) {
        if (parentId == null) {
            return;
        }
        if (parentId.equals(selfId)) {
            throw new BusinessException(400, "父角色不能是自身");
        }
        Long cursor = parentId;
        int depth = 1;
        while (cursor != null) {
            if (cursor.equals(selfId)) {
                throw new BusinessException(400, "角色继承不能成环");
            }
            cursor = parentLookup.apply(cursor);
            if (++depth > MAX_DEPTH) {
                throw new BusinessException(400, "角色继承层级不能超过 " + MAX_DEPTH + " 层");
            }
        }
    }
}
