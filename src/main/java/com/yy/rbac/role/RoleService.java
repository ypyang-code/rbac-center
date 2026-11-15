package com.yy.rbac.role;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yy.rbac.common.BusinessException;
import com.yy.rbac.common.PageResp;
import com.yy.rbac.permission.AfterCommit;
import com.yy.rbac.permission.PermissionCache;
import com.yy.rbac.permission.PermissionMapper;
import com.yy.rbac.resource.SysResource;
import com.yy.rbac.resource.SysResourceMapper;
import com.yy.rbac.user.SysUserRole;
import com.yy.rbac.user.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class RoleService {

    private static final int MAX_DEPTH = 10;

    private final SysRoleMapper roleMapper;
    private final SysRoleResourceMapper roleResourceMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysResourceMapper resourceMapper;
    private final PermissionCache permissionCache;
    private final PermissionMapper permissionMapper;

    public PageResp<RoleDtos.Resp> page(String keyword, long page, long size) {
        LambdaQueryWrapper<SysRole> query = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            query.and(w -> w.like(SysRole::getName, keyword).or().like(SysRole::getCode, keyword));
        }
        query.orderByAsc(SysRole::getId);
        Page<SysRole> result = roleMapper.selectPage(new Page<>(page, size), query);
        return PageResp.of(result, result.getRecords().stream().map(RoleDtos.Resp::of).toList());
    }

    public List<RoleDtos.TreeNode> tree() {
        List<SysRole> roles = roleMapper.selectList(
                new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId));
        Map<Long, List<SysRole>> byParent = new HashMap<>();
        for (SysRole role : roles) {
            byParent.computeIfAbsent(role.getParentId(), key -> new ArrayList<>()).add(role);
        }
        return buildTree(byParent, null);
    }

    public RoleDtos.Resp create(RoleDtos.CreateReq req) {
        Long exists = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>().eq(SysRole::getCode, req.code()));
        if (exists > 0) {
            throw new BusinessException(400, "角色编码已存在");
        }
        validateParent(req.parentId(), null);
        SysRole role = new SysRole();
        role.setCode(req.code());
        role.setName(req.name());
        role.setDescription(req.description());
        role.setParentId(req.parentId());
        role.setStatus(req.status() == null ? 1 : req.status());
        roleMapper.insert(role);
        return RoleDtos.Resp.of(roleMapper.selectById(role.getId()));
    }

    @Transactional
    public RoleDtos.Resp update(Long id, RoleDtos.UpdateReq req) {
        SysRole role = requireRole(id);
        role.setName(req.name());
        role.setDescription(req.description());
        if (req.status() != null) {
            role.setStatus(req.status());
        }
        if (!Objects.equals(role.getParentId(), req.parentId())) {
            validateParent(req.parentId(), id);
            // updateById 默认跳过 null 字段，父角色置空（移到根）必须显式 set
            roleMapper.update(null, new LambdaUpdateWrapper<SysRole>()
                    .eq(SysRole::getId, id)
                    .set(SysRole::getParentId, req.parentId()));
            role.setParentId(req.parentId());
        }
        roleMapper.updateById(role);
        // 父角色变化会影响自身及所有子孙角色的权限，子树用户全部失效
        List<Long> userIds = permissionMapper.selectUserIdsByRoleId(id);
        AfterCommit.run(() -> userIds.forEach(permissionCache::evict));
        return RoleDtos.Resp.of(roleMapper.selectById(id));
    }

    @Transactional
    public void delete(Long id) {
        SysRole role = requireRole(id);
        if ("admin".equals(role.getCode())) {
            throw new BusinessException(400, "内置管理员角色不可删除");
        }
        Long children = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>().eq(SysRole::getParentId, id));
        if (children > 0) {
            throw new BusinessException(400, "存在子角色，不能删除");
        }
        List<Long> userIds = permissionMapper.selectUserIdsByRoleId(id);
        roleResourceMapper.delete(new LambdaQueryWrapper<SysRoleResource>().eq(SysRoleResource::getRoleId, id));
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, id));
        roleMapper.deleteById(id);
        AfterCommit.run(() -> userIds.forEach(permissionCache::evict));
    }

    public List<Long> resourceIds(Long roleId) {
        requireRole(roleId);
        return roleResourceMapper.selectList(
                        new LambdaQueryWrapper<SysRoleResource>().eq(SysRoleResource::getRoleId, roleId))
                .stream().map(SysRoleResource::getResourceId).toList();
    }

    @Transactional
    public void assignResources(Long roleId, List<Long> resourceIds) {
        requireRole(roleId);
        List<Long> ids = resourceIds.stream().distinct().toList();
        if (!ids.isEmpty()) {
            Long count = resourceMapper.selectCount(new LambdaQueryWrapper<SysResource>().in(SysResource::getId, ids));
            if (count != ids.size()) {
                throw new BusinessException(400, "存在不合法的资源 id");
            }
        }
        roleResourceMapper.delete(new LambdaQueryWrapper<SysRoleResource>().eq(SysRoleResource::getRoleId, roleId));
        ids.forEach(resourceId -> roleResourceMapper.insert(new SysRoleResource(roleId, resourceId)));
        List<Long> userIds = permissionMapper.selectUserIdsByRoleId(roleId);
        AfterCommit.run(() -> userIds.forEach(permissionCache::evict));
    }

    private void validateParent(Long parentId, Long selfId) {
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
            SysRole parent = roleMapper.selectById(cursor);
            if (parent == null) {
                throw new BusinessException(400, "父角色不存在");
            }
            cursor = parent.getParentId();
            if (++depth > MAX_DEPTH) {
                throw new BusinessException(400, "角色继承层级不能超过 " + MAX_DEPTH + " 层");
            }
        }
    }

    private List<RoleDtos.TreeNode> buildTree(Map<Long, List<SysRole>> byParent, Long parentId) {
        return byParent.getOrDefault(parentId, List.of()).stream()
                .map(role -> RoleDtos.TreeNode.of(role, buildTree(byParent, role.getId())))
                .toList();
    }

    private SysRole requireRole(Long id) {
        SysRole role = roleMapper.selectById(id);
        if (role == null) {
            throw new BusinessException(404, "角色不存在");
        }
        return role;
    }
}
