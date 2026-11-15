package com.yy.rbac.role;

import com.yy.rbac.common.PageResp;
import com.yy.rbac.common.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
@RequestMapping("/api/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @GetMapping
    public Result<PageResp<RoleDtos.Resp>> page(@RequestParam(required = false) String keyword,
                                                @RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "10") long size) {
        return Result.ok(roleService.page(keyword, page, size));
    }

    @PostMapping
    public Result<RoleDtos.Resp> create(@Valid @RequestBody RoleDtos.CreateReq req) {
        return Result.ok(roleService.create(req));
    }

    @PutMapping("/{id}")
    public Result<RoleDtos.Resp> update(@PathVariable Long id, @Valid @RequestBody RoleDtos.UpdateReq req) {
        return Result.ok(roleService.update(id, req));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        roleService.delete(id);
        return Result.ok();
    }

    @GetMapping("/{id}/resources")
    public Result<List<Long>> resourceIds(@PathVariable Long id) {
        return Result.ok(roleService.resourceIds(id));
    }

    @PutMapping("/{id}/resources")
    public Result<Void> assignResources(@PathVariable Long id,
                                        @Valid @RequestBody RoleDtos.AssignResourcesReq req) {
        roleService.assignResources(id, req.resourceIds());
        return Result.ok();
    }
}
