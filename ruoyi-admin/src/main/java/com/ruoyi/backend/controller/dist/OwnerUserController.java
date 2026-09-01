package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.OwnerUserManageQueryDTO;
import com.ruoyi.backend.entity.dto.OwnerUserManageSaveDTO;
import com.ruoyi.backend.entity.dto.OwnerUserStatusUpdateDTO;
import com.ruoyi.backend.entity.vo.OwnerUserManageVO;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 车主账号后台管理接口，与六级分销组织管理入口隔离。 */
@RestController
@RequestMapping("/owner-user")
@RequiredArgsConstructor
public class OwnerUserController {
    private final IDistUserService distUserService;

    @PreAuthorize("@ss.hasPermi('owner:user:list')")
    @PostMapping("/list")
    public Result<IPage<OwnerUserManageVO>> list(@RequestBody(required = false) OwnerUserManageQueryDTO query) {
        return Result.success(distUserService.listOwnerManagePage(query == null ? new OwnerUserManageQueryDTO() : query));
    }

    @PreAuthorize("@ss.hasPermi('owner:user:query')")
    @GetMapping
    public Result<OwnerUserManageVO> getInfo(@RequestParam Long id) {
        return Result.success(distUserService.getOwnerManageInfo(id));
    }

    @Log(title = "车主用户管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('owner:user:edit')")
    @PutMapping
    public Result<Void> edit(@Valid @RequestBody OwnerUserManageSaveDTO dto) {
        distUserService.editOwnerUser(dto);
        return Result.success();
    }

    @Log(title = "车主账号状态管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('owner:user:status')")
    @PutMapping("/status")
    public Result<Void> updateStatus(@Valid @RequestBody OwnerUserStatusUpdateDTO dto) {
        distUserService.updateOwnerUserStatus(dto);
        return Result.success();
    }
}
