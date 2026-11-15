package com.yy.rbac.role;

import com.yy.rbac.common.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoleHierarchyTest {

    @Test
    void rootRoleNeedsNoParent() {
        assertThatCode(() -> RoleHierarchy.validateParent(null, 1L, id -> {
            throw new AssertionError("根角色不应查父");
        })).doesNotThrowAnyException();
    }

    @Test
    void rejectsSelfAsParent() {
        assertThatThrownBy(() -> RoleHierarchy.validateParent(1L, 1L, id -> null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("自身");
    }

    @Test
    void rejectsMissingParent() {
        assertThatThrownBy(() -> RoleHierarchy.validateParent(99L, 1L, id -> {
            throw new BusinessException(400, "父角色不存在");
        })).isInstanceOf(BusinessException.class)
                .hasMessageContaining("父角色不存在");
    }

    @Test
    void rejectsCycle() {
        Map<Long, Long> parents = new HashMap<>();
        parents.put(1L, 2L);
        parents.put(2L, 1L);

        assertThatThrownBy(() -> RoleHierarchy.validateParent(2L, 1L, parents::get))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("成环");
    }

    @Test
    void rejectsChainDeeperThanLimit() {
        Map<Long, Long> parents = new HashMap<>();
        for (long i = 1; i <= 10; i++) {
            parents.put(i, i + 1);
        }

        assertThatThrownBy(() -> RoleHierarchy.validateParent(1L, null, parents::get))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("10 层");
    }

    @Test
    void acceptsLegalChain() {
        Map<Long, Long> parents = new HashMap<>();
        parents.put(1L, 2L);
        parents.put(2L, null);

        assertThatCode(() -> RoleHierarchy.validateParent(1L, 3L, parents::get))
                .doesNotThrowAnyException();
    }
}
