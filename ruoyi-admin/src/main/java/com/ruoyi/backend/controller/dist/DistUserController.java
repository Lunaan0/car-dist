package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistUserChangeLogQueryDTO;
import com.ruoyi.backend.entity.dto.DistUserEmployeeUpdateDTO;
import com.ruoyi.backend.entity.dto.DistUserManageQueryDTO;
import com.ruoyi.backend.entity.dto.DistUserManageSaveDTO;
import com.ruoyi.backend.entity.dto.DistUserParentBindDTO;
import com.ruoyi.backend.entity.dto.DistUserPermissionResetDTO;
import com.ruoyi.backend.entity.dto.DistUserRegionUpdateDTO;
import com.ruoyi.backend.entity.dto.DistUserStatusUpdateDTO;
import com.ruoyi.backend.entity.vo.DistUserArchiveVO;
import com.ruoyi.backend.entity.vo.DistUserChangeLogVO;
import com.ruoyi.backend.entity.vo.DistUserDashboardVO;
import com.ruoyi.backend.entity.vo.DistUserManageVO;
import com.ruoyi.backend.entity.vo.DistUserOptionVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleOptionVO;
import com.ruoyi.backend.entity.vo.DistUserTreeNodeVO;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import jakarta.servlet.http.HttpServletResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/dist-user")
@RequiredArgsConstructor
public class DistUserController {

    private final IDistUserService distUserService;

    @PreAuthorize("@ss.hasPermi('dist:user:list')")
    @PostMapping("/list")
    public Result<IPage<DistUserManageVO>> list(@RequestBody(required = false) DistUserManageQueryDTO query) {
        return Result.success(distUserService.listManagePage(query == null ? new DistUserManageQueryDTO() : query));
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/dashboard")
    public Result<DistUserDashboardVO> dashboard() {
        return Result.success(distUserService.getDashboard());
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/tree")
    public Result<List<DistUserTreeNodeVO>> tree() {
        return Result.success(distUserService.getOrganizationTree());
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/archive/{id}")
    public Result<DistUserArchiveVO> archive(@PathVariable Long id) {
        return Result.success(distUserService.getArchive(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/parent-options")
    public Result<List<DistUserOptionVO>> parentOptions(@RequestParam Integer level,
                                                        @RequestParam(required = false) Long excludeUserId) {
        return Result.success(distUserService.getParentOptions(level, excludeUserId));
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/permission-role-options")
    public Result<List<DistPermissionRoleOptionVO>> permissionRoleOptions() {
        return Result.success(distUserService.getPermissionRoleOptions());
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/{id}")
    public Result<DistUser> getInfo(@PathVariable Long id) {
        return Result.success(distUserService.getManageInfo(id));
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:user:add')")
    @PostMapping
    public Result<Void> add(@Valid @RequestBody DistUserManageSaveDTO dto) {
        distUserService.addDistUser(dto);
        return Result.success();
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PutMapping
    public Result<Void> edit(@Valid @RequestBody DistUserManageSaveDTO dto) {
        distUserService.editDistUser(dto);
        return Result.success();
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PutMapping("/employee")
    public Result<Void> updateEmployeeFlag(@Valid @RequestBody DistUserEmployeeUpdateDTO dto) {
        distUserService.updateEmployeeFlag(dto);
        return Result.success();
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PutMapping("/parent")
    public Result<Void> bindParent(@Valid @RequestBody DistUserParentBindDTO dto) {
        distUserService.bindParent(dto);
        return Result.success();
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PutMapping("/region")
    public Result<Void> updateRegion(@Valid @RequestBody DistUserRegionUpdateDTO dto) {
        distUserService.updateRegion(dto);
        return Result.success();
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PutMapping("/status")
    public Result<Void> updateStatus(@Valid @RequestBody DistUserStatusUpdateDTO dto) {
        distUserService.updateStatus(dto);
        return Result.success();
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:reset')")
    @PutMapping("/reset-permission")
    public Result<Void> resetPermission(@Valid @RequestBody DistUserPermissionResetDTO dto) {
        distUserService.resetPermission(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @PostMapping("/change-log/list")
    public Result<IPage<DistUserChangeLogVO>> changeLogList(@RequestBody(required = false) DistUserChangeLogQueryDTO query) {
        return Result.success(distUserService.listChangeLogs(query == null ? new DistUserChangeLogQueryDTO() : query));
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('dist:user:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response, DistUserManageQueryDTO query) {
        IPage<DistUserManageVO> page = distUserService.listManagePage(query == null ? new DistUserManageQueryDTO() : query);
        ExcelUtil<DistUserManageVO> util = new ExcelUtil<>(DistUserManageVO.class);
        util.exportExcel(response, page.getRecords(), "六级组织架构账号数据");
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.DELETE)
    @PreAuthorize("@ss.hasPermi('dist:user:remove')")
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        distUserService.removeDistUser(ids);
        return Result.success();
    }
}
