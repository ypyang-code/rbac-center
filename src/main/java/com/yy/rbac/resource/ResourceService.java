package com.yy.rbac.resource;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yy.rbac.common.BusinessException;
import com.yy.rbac.permission.AfterCommit;
import com.yy.rbac.permission.PermissionCache;
import com.yy.rbac.role.SysRoleResource;
import com.yy.rbac.role.SysRoleResourceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ResourceService {

    private final SysResourceMapper resourceMapper;
    private final SysRoleResourceMapper roleResourceMapper;
    private final PermissionCache permissionCache;

    public List<ResourceDtos.TreeNode> tree() {
        List<SysResource> all = resourceMapper.selectList(new LambdaQueryWrapper<SysResource>()
                .orderByAsc(SysResource::getSort).orderByAsc(SysResource::getId));
        Map<Long, List<SysResource>> children = new LinkedHashMap<>();
        for (SysResource resource : all) {
            children.computeIfAbsent(resource.getParentId(), key -> new ArrayList<>()).add(resource);
        }
        return buildNodes(children.get(null), children);
    }

    public List<ResourceDtos.Resp> listByParent(Long parentId) {
        LambdaQueryWrapper<SysResource> query = new LambdaQueryWrapper<SysResource>()
                .orderByAsc(SysResource::getSort).orderByAsc(SysResource::getId);
        if (parentId == null) {
            query.isNull(SysResource::getParentId);
        } else {
            query.eq(SysResource::getParentId, parentId);
        }
        return resourceMapper.selectList(query).stream().map(ResourceDtos.Resp::of).toList();
    }

    public ResourceDtos.Resp create(ResourceDtos.CreateReq req) {
        if (req.parentId() != null) {
            requireResource(req.parentId());
        }
        Long exists = resourceMapper.selectCount(
                new LambdaQueryWrapper<SysResource>().eq(SysResource::getCode, req.code()));
        if (exists > 0) {
            throw new BusinessException(400, "权限标识已存在");
        }
        SysResource resource = new SysResource();
        resource.setParentId(req.parentId());
        resource.setCode(req.code());
        resource.setName(req.name());
        resource.setType(req.type() == null ? 3 : req.type());
        resource.setPath(req.path());
        resource.setMethod(req.method());
        resource.setSort(req.sort() == null ? 0 : req.sort());
        resource.setStatus(req.status() == null ? 1 : req.status());
        resourceMapper.insert(resource);
        return ResourceDtos.Resp.of(resourceMapper.selectById(resource.getId()));
    }

    public ResourceDtos.Resp update(Long id, ResourceDtos.UpdateReq req) {
        SysResource resource = requireResource(id);
        if (req.parentId() != null && !Objects.equals(req.parentId(), resource.getParentId())) {
            if (Objects.equals(req.parentId(), id)) {
                throw new BusinessException(400, "父资源不能是自身");
            }
            requireResource(req.parentId());
            assertNoCycle(id, req.parentId());
            resource.setParentId(req.parentId());
        }
        resource.setName(req.name());
        if (req.type() != null) {
            resource.setType(req.type());
        }
        if (StringUtils.hasText(req.path())) {
            resource.setPath(req.path());
        }
        if (StringUtils.hasText(req.method())) {
            resource.setMethod(req.method());
        }
        if (req.sort() != null) {
            resource.setSort(req.sort());
        }
        if (req.status() != null) {
            resource.setStatus(req.status());
        }
        resourceMapper.updateById(resource);
        permissionCache.evictAll();
        return ResourceDtos.Resp.of(resourceMapper.selectById(id));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        requireResource(id);
        Long children = resourceMapper.selectCount(
                new LambdaQueryWrapper<SysResource>().eq(SysResource::getParentId, id));
        if (children > 0) {
            throw new BusinessException(400, "存在子资源，不能删除");
        }
        roleResourceMapper.delete(
                new LambdaQueryWrapper<SysRoleResource>().eq(SysRoleResource::getResourceId, id));
        resourceMapper.deleteById(id);
        AfterCommit.run(permissionCache::evictAll);
    }

    /** 从新的父节点往上走，若走回自己则说明成环。 */
    private void assertNoCycle(Long id, Long parentId) {
        Long cursor = parentId;
        int guard = 0;
        while (cursor != null && guard++ < 64) {
            if (Objects.equals(cursor, id)) {
                throw new BusinessException(400, "父资源不能是自己的子节点");
            }
            SysResource parent = resourceMapper.selectById(cursor);
            cursor = parent == null ? null : parent.getParentId();
        }
    }

    private List<ResourceDtos.TreeNode> buildNodes(List<SysResource> level, Map<Long, List<SysResource>> children) {
        if (level == null) {
            return List.of();
        }
        return level.stream()
                .map(resource -> new ResourceDtos.TreeNode(
                        resource.getId(), resource.getCode(), resource.getName(), resource.getType(),
                        resource.getPath(), resource.getMethod(), resource.getSort(), resource.getStatus(),
                        buildNodes(children.get(resource.getId()), children)))
                .toList();
    }

    private SysResource requireResource(Long id) {
        SysResource resource = resourceMapper.selectById(id);
        if (resource == null) {
            throw new BusinessException(404, "资源不存在");
        }
        return resource;
    }
}
