package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.DistPermissionRoleQueryDTO;
import com.ruoyi.backend.entity.dto.DistPermissionRoleSaveDTO;
import com.ruoyi.backend.entity.dto.DistPermissionRoleStatusDTO;
import com.ruoyi.backend.entity.vo.DistPermissionMenuTreeNodeVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleDetailVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleOptionVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleVO;
import com.ruoyi.backend.service.IDistPermissionRoleService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/dist-role")
@RequiredArgsConstructor
public class DistPermissionRoleController {

    private final IDistPermissionRoleService distPermissionRoleService;

    @PreAuthorize("@ss.hasPermi('dist:role:list')")
    @PostMapping("/list")
    public Result<IPage<DistPermissionRoleVO>> list(@RequestBody(required = false) DistPermissionRoleQueryDTO query) {
        return Result.success(distPermissionRoleService.listPage(query == null ? new DistPermissionRoleQueryDTO() : query));
    }

    @PreAuthorize("@ss.hasPermi('dist:role:query')")
    @GetMapping("/{id}")
    public Result<DistPermissionRoleDetailVO> getInfo(@PathVariable Long id) {
        return Result.success(distPermissionRoleService.getDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:role:query')")
    @GetMapping("/menu-tree")
    public Result<List<DistPermissionMenuTreeNodeVO>> menuTree() {
        return Result.success(distPermissionRoleService.getMenuTree());
    }

    @PreAuthorize("@ss.hasPermi('dist:role:query')")
    @GetMapping("/options")
    public Result<List<DistPermissionRoleOptionVO>> options() {
        return Result.success(distPermissionRoleService.listEnabledOptions());
    }

    @Log(title = "分销权限角色", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:role:add')")
    @PostMapping
    public Result<Void> add(@Valid @RequestBody DistPermissionRoleSaveDTO dto) {
        distPermissionRoleService.addRole(dto);
        return Result.success();
    }

    @Log(title = "分销权限角色", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:role:edit')")
    @PutMapping
    public Result<Void> edit(@Valid @RequestBody DistPermissionRoleSaveDTO dto) {
        distPermissionRoleService.updateRole(dto);
        return Result.success();
    }

    @Log(title = "分销权限角色", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:role:edit')")
    @PutMapping("/status")
    public Result<Void> changeStatus(@Valid @RequestBody DistPermissionRoleStatusDTO dto) {
        distPermissionRoleService.changeStatus(dto);
        return Result.success();
    }

    @Log(title = "分销权限角色", businessType = BusinessType.DELETE)
    @PreAuthorize("@ss.hasPermi('dist:role:remove')")
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        distPermissionRoleService.removeRoles(ids);
        return Result.success();
    }
}
