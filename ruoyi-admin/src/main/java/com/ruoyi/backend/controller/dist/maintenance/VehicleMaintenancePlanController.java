package com.ruoyi.backend.controller.dist.maintenance;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarMaintenancePlanEvent;
import com.ruoyi.backend.entity.dto.CarMaintenanceManualReminderDTO;
import com.ruoyi.backend.entity.dto.CarMaintenanceMileageUpdateDTO;
import com.ruoyi.backend.entity.dto.CarMaintenancePlanQueryDTO;
import com.ruoyi.backend.entity.dto.CarMaintenancePlanUpdateDTO;
import com.ruoyi.backend.entity.dto.CarMaintenanceRuleSaveDTO;
import com.ruoyi.backend.entity.vo.CarMaintenancePlanVO;
import com.ruoyi.backend.entity.vo.CarMaintenanceReminderRecordVO;
import com.ruoyi.backend.entity.vo.CarMaintenanceRuleVO;
import com.ruoyi.backend.service.VehicleMaintenancePlanService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 总部与售后部维护已交付车辆保养计划的后台接口。 */
@RestController
@RequestMapping("/dist-admin/vehicle-maintenance")
@RequiredArgsConstructor
public class VehicleMaintenancePlanController {

    private final VehicleMaintenancePlanService service;

    @PreAuthorize("@ss.hasPermi('dist:vehicleMaintenance:list')")
    @GetMapping("/plans")
    public Result<IPage<CarMaintenancePlanVO>> listPlans(@Valid CarMaintenancePlanQueryDTO query) {
        return Result.success(service.listPlans(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:vehicleMaintenance:query')")
    @GetMapping("/plans/{id}")
    public Result<CarMaintenancePlanVO> getPlan(@PathVariable Long id) {
        return Result.success(service.getPlan(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:vehicleMaintenance:history')")
    @GetMapping("/plans/{id}/events")
    public Result<IPage<CarMaintenancePlanEvent>> listEvents(@PathVariable Long id,
                                                              @RequestParam(defaultValue = "1") Integer pageNum,
                                                              @RequestParam(defaultValue = "20") Integer pageSize) {
        return Result.success(service.listEvents(id, pageNum, pageSize));
    }

    @PreAuthorize("@ss.hasPermi('dist:vehicleMaintenance:history')")
    @GetMapping("/events")
    public Result<IPage<CarMaintenanceReminderRecordVO>> listReminderEvents(
        @RequestParam(defaultValue = "1") Integer pageNum,
        @RequestParam(defaultValue = "20") Integer pageSize) {
        return Result.success(service.listReminderEvents(pageNum, pageSize));
    }

    @PreAuthorize("@ss.hasPermi('dist:vehicleMaintenance:mileage')")
    @Log(title = "车辆保养里程", businessType = BusinessType.UPDATE)
    @PutMapping("/plans/{id}/mileage")
    public Result<CarMaintenancePlanVO> updateMileage(@PathVariable Long id,
                                                       @Valid @RequestBody CarMaintenanceMileageUpdateDTO dto) {
        return Result.success(service.updateMileage(id, dto));
    }

    @PreAuthorize("@ss.hasPermi('dist:vehicleMaintenance:edit')")
    @Log(title = "车辆保养计划", businessType = BusinessType.UPDATE)
    @PutMapping("/plans/{id}")
    public Result<CarMaintenancePlanVO> updatePlan(@PathVariable Long id,
                                                    @Valid @RequestBody CarMaintenancePlanUpdateDTO dto) {
        return Result.success(service.updatePlan(id, dto));
    }

    @PreAuthorize("@ss.hasPermi('dist:vehicleMaintenance:remind')")
    @Log(title = "车辆保养人工提醒", businessType = BusinessType.OTHER)
    @PostMapping("/plans/{id}/reminders")
    public Result<Void> sendReminder(@PathVariable Long id,
                                     @Valid @RequestBody CarMaintenanceManualReminderDTO dto) {
        service.sendManualReminder(id, dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:vehicleMaintenance:ruleQuery')")
    @GetMapping("/rules")
    public Result<IPage<CarMaintenanceRuleVO>> listRules(
        @RequestParam(defaultValue = "1") Integer pageNum,
        @RequestParam(defaultValue = "10") Integer pageSize,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) Boolean enabled) {
        return Result.success(service.listRules(pageNum, pageSize, keyword, enabled));
    }

    @PreAuthorize("@ss.hasPermi('dist:vehicleMaintenance:ruleEdit')")
    @Log(title = "厂家保养规则", businessType = BusinessType.UPDATE)
    @PutMapping("/rules")
    public Result<Long> saveRule(@Valid @RequestBody CarMaintenanceRuleSaveDTO dto) {
        return Result.success(service.saveRule(dto));
    }
}
