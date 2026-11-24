package com.yy.rbac.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yy.rbac.common.BusinessException;
import com.yy.rbac.common.PageResp;
import com.yy.rbac.permission.AfterCommit;
import com.yy.rbac.permission.PermissionCache;
import com.yy.rbac.role.SysRole;
import com.yy.rbac.role.SysRoleMapper;
import com.yy.rbac.security.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final PermissionCache permissionCache;

    public PageResp<UserDtos.Resp> page(String keyword, long page, long size) {
        LambdaQueryWrapper<SysUser> query = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            query.and(w -> w.like(SysUser::getUsername, keyword).or().like(SysUser::getNickname, keyword));
        }
        query.orderByAsc(SysUser::getId);
        Page<SysUser> result = userMapper.selectPage(new Page<>(page, size), query);
        return PageResp.of(result, result.getRecords().stream().map(UserDtos.Resp::of).toList());
    }

    public UserDtos.Resp create(UserDtos.CreateReq req) {
        Long exists = userMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, req.username()));
        if (exists > 0) {
            throw new BusinessException(400, "用户名已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(req.username());
        user.setPassword(passwordEncoder.encode(req.password()));
        user.setNickname(req.nickname());
        user.setStatus(req.status() == null ? 1 : req.status());
        userMapper.insert(user);
        return UserDtos.Resp.of(userMapper.selectById(user.getId()));
    }

    public UserDtos.Resp update(Long id, UserDtos.UpdateReq req) {
        SysUser user = requireUser(id);
        if (req.nickname() != null) {
            user.setNickname(req.nickname());
        }
        if (req.status() != null) {
            user.setStatus(req.status());
        }
        userMapper.updateById(user);
        return UserDtos.Resp.of(userMapper.selectById(id));
    }

    public void changePassword(Long id, UserDtos.PasswordReq req) {
        SysUser user = requireUser(id);
        user.setPassword(passwordEncoder.encode(req.password()));
        userMapper.updateById(user);
        // 改密后旧会话全部失效：所有 access token 的 ver 不再匹配
        tokenService.invalidateSessions(id);
    }

    /**
     * 强制下线：tokenVersion +1，旧 access token 立即 401；同时清空 refresh token。
     */
    public void kick(Long id) {
        requireUser(id);
        tokenService.invalidateSessions(id);
    }

    public List<UserDtos.OnlineResp> onlineUsers() {
        List<Long> ids = tokenService.onlineUserIds();
        if (ids.isEmpty()) {
            return List.of();
        }
        return userMapper.selectBatchIds(ids).stream()
                .sorted(Comparator.comparing(SysUser::getLastLoginAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(UserDtos.OnlineResp::of)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long currentUserId, Long id) {
        SysUser user = requireUser(id);
        if (id.equals(currentUserId)) {
            throw new BusinessException(400, "不能删除当前登录用户");
        }
        if ("admin".equals(user.getUsername())) {
            throw new BusinessException(400, "内置管理员不可删除");
        }
        tokenService.invalidateSessions(id);
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, id));
        userMapper.deleteById(id);
        AfterCommit.run(() -> permissionCache.evict(id));
    }

    public List<Long> roleIds(Long userId) {
        requireUser(userId);
        return userRoleMapper.selectList(
                        new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId))
                .stream().map(SysUserRole::getRoleId).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void assignRoles(Long userId, List<Long> roleIds) {
        requireUser(userId);
        List<Long> ids = roleIds.stream().distinct().toList();
        if (!ids.isEmpty()) {
            Long count = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>().in(SysRole::getId, ids));
            if (count != ids.size()) {
                throw new BusinessException(400, "存在不合法的角色 id");
            }
        }
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId));
        ids.forEach(roleId -> userRoleMapper.insert(new SysUserRole(userId, roleId)));
        AfterCommit.run(() -> permissionCache.evict(userId));
    }

    private SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        return user;
    }
}
