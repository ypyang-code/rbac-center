package com.yy.rbac.resource;

import com.yy.rbac.common.Result;
import com.yy.rbac.permission.RequiresPermission;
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
@RequestMapping("/api/resources")
@RequiredArgsConstructor
public class ResourceController {

    private final ResourceService resourceService;

    @GetMapping("/tree")
    @RequiresPermission("system:resource:list")
    public Result<List<ResourceDtos.TreeNode>> tree() {
        return Result.ok(resourceService.tree());
    }

    @GetMapping
    @RequiresPermission("system:resource:list")
    public Result<List<ResourceDtos.Resp>> list(@RequestParam(required = false) Long parentId) {
        return Result.ok(resourceService.listByParent(parentId));
    }

    @PostMapping
    @RequiresPermission("system:resource:create")
    public Result<ResourceDtos.Resp> create(@Valid @RequestBody ResourceDtos.CreateReq req) {
        return Result.ok(resourceService.create(req));
    }

    @PutMapping("/{id}")
    @RequiresPermission("system:resource:update")
    public Result<ResourceDtos.Resp> update(@PathVariable Long id, @Valid @RequestBody ResourceDtos.UpdateReq req) {
        return Result.ok(resourceService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("system:resource:delete")
    public Result<Void> delete(@PathVariable Long id) {
        resourceService.delete(id);
        return Result.ok();
    }
}
