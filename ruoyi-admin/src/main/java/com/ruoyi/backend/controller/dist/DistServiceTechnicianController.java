package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.dto.ServiceTechnicianAuditDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianAssignDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianStatusDTO;
import com.ruoyi.backend.service.IDistServiceTechnicianService;
import com.ruoyi.backend.service.ServiceTechnicianDispatchService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.PageUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;

/** 后台统一审核和管理两类服务技师。 */
@RestController
@RequestMapping("/dist/service-technician")
@RequiredArgsConstructor
public class DistServiceTechnicianController {
    private final IDistServiceTechnicianService technicianService;
    private final ServiceTechnicianDispatchService dispatchService;

    @PreAuthorize("@ss.hasPermi('dist:service-technician:list')")
    @GetMapping("/list")
    public Result<IPage<DistServiceTechnician>> list(@RequestParam(defaultValue = "1") Integer pageNum,
                                                       @RequestParam(defaultValue = "10") Integer pageSize,
                                                       @RequestParam(required = false) String auditStatus,
                                                       @RequestParam(required = false) String keyword) {
        int normalizedPageNum = PageUtils.normalizePageNum(pageNum);
        int normalizedPageSize = PageUtils.normalizePageSize(pageSize, 10, 100);
        return Result.success(technicianService.page(new Page<>(normalizedPageNum, normalizedPageSize), new LambdaQueryWrapper<DistServiceTechnician>()
            .eq(DistServiceTechnician::getDelFlag, "0")
            .eq(auditStatus != null && !auditStatus.trim().isEmpty(), DistServiceTechnician::getAuditStatus, auditStatus)
            .and(keyword != null && !keyword.trim().isEmpty(), wrapper -> wrapper
                .like(DistServiceTechnician::getName, keyword.trim()).or().like(DistServiceTechnician::getPhone, keyword.trim()))
            .orderByDesc(DistServiceTechnician::getId)));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:list')")
    @GetMapping("/{id}")
    public Result<DistServiceTechnician> detail(@PathVariable Long id) {
        DistServiceTechnician technician = technicianService.getById(id);
        if (technician == null || !"0".equals(technician.getDelFlag())) {
            return Result.error("技师档案不存在");
        }
        return Result.success(technician);
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:audit')")
    @Log(title = "服务技师审核", businessType = BusinessType.UPDATE)
    @PutMapping("/audit")
    public Result<Void> audit(@Valid @RequestBody ServiceTechnicianAuditDTO dto) { technicianService.audit(dto); return Result.success(); }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:status')")
    @Log(title = "服务技师接单状态", businessType = BusinessType.UPDATE)
    @PutMapping("/service-status")
    public Result<Void> updateServiceStatus(@Valid @RequestBody ServiceTechnicianStatusDTO dto) {
        technicianService.updateServiceStatus(dto.getTechnicianId(), dto.getServiceStatus());
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:dispatch')")
    @GetMapping("/candidates")
    public Result<java.util.List<DistServiceTechnician>> candidates(@RequestParam String orderType) {
        return Result.success(dispatchService.listCandidates(orderType));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:dispatch')")
    @Log(title = "服务订单派单", businessType = BusinessType.UPDATE)
    @PutMapping("/orders/{orderType}/{orderId}/assign")
    public Result<Void> assign(@org.springframework.web.bind.annotation.PathVariable String orderType,
                               @org.springframework.web.bind.annotation.PathVariable Long orderId,
                               @Valid @RequestBody ServiceTechnicianAssignDTO dto) {
        dispatchService.assign(orderType, orderId, dto.getTechnicianId());
        return Result.success();
    }
}
