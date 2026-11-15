package com.yy.rbac.role;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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

import java.util.List;

@Service
@RequiredArgsConstructor
public class RoleService {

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

    public RoleDtos.Resp create(RoleDtos.CreateReq req) {
        Long exists = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>().eq(SysRole::getCode, req.code()));
        if (exists > 0) {
            throw new BusinessException(400, "角色编码已存在");
        }
        SysRole role = new SysRole();
        role.setCode(req.code());
        role.setName(req.name());
        role.setDescription(req.description());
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
        roleMapper.updateById(role);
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

    private SysRole requireRole(Long id) {
        SysRole role = roleMapper.selectById(id);
        if (role == null) {
            throw new BusinessException(404, "角色不存在");
        }
        return role;
    }
}
