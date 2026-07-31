package com.ruoyi.backend.controller.dist.maintenance;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.backend.entity.domain.DistMaintenanceService;
import com.ruoyi.backend.entity.vo.DistMaintenanceServiceManageVO;
import com.ruoyi.backend.entity.dto.DistMaintenanceServicePageDTO;
import com.ruoyi.backend.service.IDistMaintenanceServiceService;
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
@RequestMapping("/dist-maintenance-service")
@RequiredArgsConstructor
public class DistMaintenanceServiceController {

    private final IDistMaintenanceServiceService distMaintenanceServiceService;

    @PreAuthorize("@ss.hasPermi('dist:maintenance-service:list')")
    @GetMapping("/list")
    public Result<IPage<DistMaintenanceServiceManageVO>> list(@RequestParam(defaultValue = "1") Integer pageNum,
                                                       @RequestParam(defaultValue = "10") Integer pageSize,
                                                       @RequestParam(required = false) String serviceName,
                                                       @RequestParam(required = false) String status) {
        DistMaintenanceServicePageDTO pageDTO = new DistMaintenanceServicePageDTO();
        pageDTO.setPageNum(pageNum);
        pageDTO.setPageSize(pageSize);
        pageDTO.setServiceName(serviceName);
        pageDTO.setStatus(status);
        IPage<DistMaintenanceServiceManageVO> result = distMaintenanceServiceService.listPage(pageDTO);
        return Result.success(result);
    }

    @PreAuthorize("@ss.hasPermi('dist:maintenance-service:query')")
    @GetMapping(value = "/{id}")
    public Result<DistMaintenanceServiceManageVO> getInfo(@PathVariable Long id) {
        return Result.success(distMaintenanceServiceService.getManageInfo(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:maintenance-service:add')")
    @Log(title = "维修服务管理", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@Validated @RequestBody DistMaintenanceService distMaintenanceService) {
        distMaintenanceServiceService.addDistMaintenanceService(distMaintenanceService);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:maintenance-service:edit')")
    @Log(title = "维修服务管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Validated @RequestBody DistMaintenanceService distMaintenanceService) {
        distMaintenanceServiceService.editDistMaintenanceService(distMaintenanceService);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:maintenance-service:remove')")
    @Log(title = "维修服务管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        distMaintenanceServiceService.removeDistMaintenanceService(ids);
        return Result.success();
    }
}
