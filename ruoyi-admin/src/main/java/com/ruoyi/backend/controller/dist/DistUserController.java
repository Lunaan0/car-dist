package com.ruoyi.backend.controller.dist;

import java.util.List;

import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistUserEmployeeUpdateDTO;
import jakarta.servlet.http.HttpServletResponse;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.backend.service.IDistUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dist-user")
@RequiredArgsConstructor
public class DistUserController {

    private final IDistUserService distUserService;

    @PreAuthorize("@ss.hasPermi('dist:user:list')")
    @PostMapping("/list")
    public Result<IPage<DistUser>> list(@RequestParam(defaultValue = "1") Integer pageNum,
                                        @RequestParam(defaultValue = "10") Integer pageSize,
                                        @RequestParam(required = false) String phone,
                                        @RequestParam(required = false) String roleType,
                                        @RequestParam(required = false) Integer level,
                                        @RequestParam(required = false) Boolean status,
                                        @RequestParam(required = false) Boolean isStoreEmployee) {
        IPage<DistUser> result = distUserService.listPage(pageNum, pageSize, phone, roleType, level, status, isStoreEmployee);
        return Result.success(result);
    }

    @Log(title = "分销用户管理", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('dist:user:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response) {
        List<DistUser> list = distUserService.list();
        ExcelUtil<DistUser> util = new ExcelUtil<>(DistUser.class);
        util.exportExcel(response, list, "分销用户数据");
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/{id}")
    public Result<DistUser> getInfo(@PathVariable Long id) {
        return Result.success(distUserService.getById(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:user:add')")
    @Log(title = "分销用户管理", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@Validated @RequestBody DistUser distUser) {
        distUserService.addDistUser(distUser);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @Log(title = "分销用户管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Validated @RequestBody DistUser distUser) {
        distUserService.editDistUser(distUser);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @Log(title = "分销用户正式员工标记", businessType = BusinessType.UPDATE)
    @PutMapping("/employee")
    public Result<Void> updateEmployeeFlag(@Validated @RequestBody DistUserEmployeeUpdateDTO dto) {
        distUserService.updateEmployeeFlag(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:user:remove')")
    @Log(title = "分销用户管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        distUserService.removeDistUser(ids);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/subordinates/{userId}")
    public Result<List<DistUser>> getSubordinates(@PathVariable Long userId) {
        return Result.success(distUserService.getSubordinates(userId));
    }
}
