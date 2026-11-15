package com.yy.rbac.role;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RoleTreeBuilderTest {

    private static SysRole role(long id, Long parentId, String code) {
        SysRole role = new SysRole();
        role.setId(id);
        role.setParentId(parentId);
        role.setCode(code);
        role.setName(code);
        role.setStatus(1);
        return role;
    }

    @Test
    void buildsNestedTree() {
        List<SysRole> roles = List.of(
                role(1, null, "root"),
                role(2, 1L, "child-a"),
                role(3, 1L, "child-b"),
                role(4, 2L, "grandchild"));

        List<RoleDtos.TreeNode> tree = RoleTreeBuilder.build(roles);

        assertThat(tree).hasSize(1);
        assertThat(tree.get(0).code()).isEqualTo("root");
        assertThat(tree.get(0).children()).hasSize(2);
        assertThat(tree.get(0).children().get(0).children())
                .extracting(RoleDtos.TreeNode::code)
                .containsExactly("grandchild");
    }

    @Test
    void keepsMultipleRoots() {
        List<RoleDtos.TreeNode> tree = RoleTreeBuilder.build(List.of(
                role(1, null, "root-a"),
                role(2, null, "root-b")));

        assertThat(tree).extracting(RoleDtos.TreeNode::code).containsExactly("root-a", "root-b");
    }

    @Test
    void handlesEmptyInput() {
        assertThat(RoleTreeBuilder.build(List.of())).isEmpty();
    }
}
