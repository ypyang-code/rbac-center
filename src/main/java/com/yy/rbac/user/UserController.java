package com.yy.rbac.user;

import com.yy.rbac.common.PageResp;
import com.yy.rbac.common.Result;
import com.yy.rbac.permission.RequiresPermission;
import com.yy.rbac.security.LoginUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    @RequiresPermission("system:user:list")
    public Result<PageResp<UserDtos.Resp>> page(@RequestParam(required = false) String keyword,
                                                @RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "10") long size) {
        return Result.ok(userService.page(keyword, page, size));
    }

    @PostMapping
    @RequiresPermission("system:user:create")
    public Result<UserDtos.Resp> create(@Valid @RequestBody UserDtos.CreateReq req) {
        return Result.ok(userService.create(req));
    }

    @PutMapping("/{id}")
    @RequiresPermission("system:user:update")
    public Result<UserDtos.Resp> update(@PathVariable Long id, @Valid @RequestBody UserDtos.UpdateReq req) {
        return Result.ok(userService.update(id, req));
    }

    @PutMapping("/{id}/password")
    @RequiresPermission("system:user:reset-password")
    public Result<Void> changePassword(@PathVariable Long id,
                                       @Valid @RequestBody UserDtos.PasswordReq req) {
        userService.changePassword(id, req);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("system:user:delete")
    public Result<Void> delete(@PathVariable Long id, @AuthenticationPrincipal LoginUser current) {
        userService.delete(current.id(), id);
        return Result.ok();
    }

    @GetMapping("/online")
    @RequiresPermission("system:user:list")
    public Result<List<UserDtos.OnlineResp>> online() {
        return Result.ok(userService.onlineUsers());
    }

    @PostMapping("/{id}/kick")
    @RequiresPermission("system:user:kick")
    public Result<Void> kick(@PathVariable Long id) {
        userService.kick(id);
        return Result.ok();
    }

    @GetMapping("/{id}/roles")
    @RequiresPermission("system:user:list")
    public Result<List<Long>> roleIds(@PathVariable Long id) {
        return Result.ok(userService.roleIds(id));
    }

    @PutMapping("/{id}/roles")
    @RequiresPermission("system:user:assign")
    public Result<Void> assignRoles(@PathVariable Long id, @Valid @RequestBody UserDtos.AssignRolesReq req) {
        userService.assignRoles(id, req.roleIds());
        return Result.ok();
    }
}
