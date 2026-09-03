package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.vo.DistServiceTechnicianManageVO;
import com.ruoyi.backend.entity.vo.DistServiceTechnicianDetailVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianCandidateVO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianAuditDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianAssignDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianProfileUpdateDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianSkillStatusDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianOrderPageDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianRatingUpdateDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianServiceCountUpdateDTO;
import com.ruoyi.backend.entity.vo.DistServiceTechnicianRatingLogVO;
import com.ruoyi.backend.entity.vo.DistServiceTechnicianServiceCountLogVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianOrderVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianRatingVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianServiceCountVO;
import com.ruoyi.backend.service.IDistServiceTechnicianService;
import com.ruoyi.backend.service.TechnicianOrderService;
import com.ruoyi.backend.service.ServiceTechnicianCertificateService;
import com.ruoyi.backend.service.ServiceTechnicianRatingService;
import com.ruoyi.backend.service.ServiceTechnicianPerformanceService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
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
    private final TechnicianOrderService technicianOrderService;
    private final ServiceTechnicianCertificateService technicianCertificateService;
    private final ServiceTechnicianRatingService technicianRatingService;
    private final ServiceTechnicianPerformanceService technicianPerformanceService;

    @PreAuthorize("@ss.hasPermi('dist:service-technician:list')")
    @GetMapping("/list")
    public Result<IPage<DistServiceTechnicianManageVO>> list(@RequestParam(defaultValue = "1") Integer pageNum,
                                                       @RequestParam(defaultValue = "10") Integer pageSize,
                                                       @RequestParam(required = false) String auditStatus,
                                                       @RequestParam(required = false) String keyword) {
        return Result.success(technicianService.listManagePage(pageNum, pageSize, auditStatus, keyword));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:list')")
    @GetMapping("/{id}")
    public Result<DistServiceTechnicianDetailVO> detail(@PathVariable Long id) {
        return Result.success(technicianService.getManageDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:list')")
    @GetMapping("/{id}/orders")
    public Result<IPage<ServiceTechnicianOrderVO>> orders(@PathVariable Long id,
                                                           @Valid ServiceTechnicianOrderPageDTO query) {
        return Result.success(technicianService.listManageOrders(id, query));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:list')")
    @GetMapping("/{id}/rating-logs")
    public Result<IPage<DistServiceTechnicianRatingLogVO>> ratingLogs(@PathVariable Long id,
                                                                       @RequestParam(defaultValue = "1") Integer pageNum,
                                                                       @RequestParam(defaultValue = "10") Integer pageSize) {
        return Result.success(technicianRatingService.listRatingLogs(id, pageNum, pageSize));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:rating-edit')")
    @Log(title = "服务技师评分调整", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/rating")
    public Result<ServiceTechnicianRatingVO> adjustRating(@PathVariable Long id,
                                                           @Valid @RequestBody ServiceTechnicianRatingUpdateDTO dto) {
        return Result.success(technicianRatingService.adjustRating(id, dto.getRating(), dto.getReason()));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:rating-edit')")
    @Log(title = "服务技师服务量调整", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/service-count")
    public Result<ServiceTechnicianServiceCountVO> adjustServiceCount(@PathVariable Long id,
                                                                        @Valid @RequestBody ServiceTechnicianServiceCountUpdateDTO dto) {
        return Result.success(technicianPerformanceService.adjustServiceCount(id, dto.getServiceCount(), dto.getReason()));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:list')")
    @GetMapping("/{id}/service-count-logs")
    public Result<IPage<DistServiceTechnicianServiceCountLogVO>> serviceCountLogs(@PathVariable Long id,
                                                                                    @RequestParam(defaultValue = "1") Integer pageNum,
                                                                                    @RequestParam(defaultValue = "10") Integer pageSize) {
        return Result.success(technicianPerformanceService.listServiceCountLogs(id, pageNum, pageSize));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:list')")
    @GetMapping("/{id}/skills/{skillId}/certificate-url")
    public Result<String> certificateUrl(@PathVariable Long id, @PathVariable Long skillId,
                                         @RequestParam String objectKey) {
        return Result.success(technicianCertificateService.getManageCertificateUrl(id, skillId, objectKey));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:audit')")
    @Log(title = "服务技师审核", businessType = BusinessType.UPDATE)
    @PutMapping("/audit")
    public Result<Void> audit(@Valid @RequestBody ServiceTechnicianAuditDTO dto) { technicianService.audit(dto); return Result.success(); }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:edit')")
    @Log(title = "服务技师技能接单状态", businessType = BusinessType.UPDATE)
    @PutMapping("/skill-status")
    public Result<Void> updateSkillServiceStatus(@Valid @RequestBody ServiceTechnicianSkillStatusDTO dto) {
        technicianService.updateSkillServiceStatus(dto.getTechnicianId(), dto.getSkillId(), dto.getServiceStatus());
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:edit')")
    @Log(title = "服务技师基础资料", businessType = BusinessType.UPDATE)
    @PutMapping("/profile")
    public Result<Void> updateProfile(@Valid @RequestBody ServiceTechnicianProfileUpdateDTO dto) {
        technicianService.updateProfile(dto.getTechnicianId(), dto.getServiceArea(), dto.getWorkYears());
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:dispatch')")
    @GetMapping("/candidates")
    public Result<java.util.List<ServiceTechnicianCandidateVO>> candidates(@RequestParam String orderType,
                                                                      @RequestParam(required = false) Long orderId) {
        return Result.success(orderId == null ? technicianOrderService.listCandidates(orderType)
            : technicianOrderService.listCandidates(orderType, orderId));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-technician:dispatch')")
    @Log(title = "服务订单派单", businessType = BusinessType.UPDATE)
    @PutMapping("/orders/{orderType}/{orderId}/assign")
    public Result<Void> assign(@org.springframework.web.bind.annotation.PathVariable String orderType,
                               @org.springframework.web.bind.annotation.PathVariable Long orderId,
                               @Valid @RequestBody ServiceTechnicianAssignDTO dto) {
        technicianOrderService.assign(orderType, orderId, dto.getTechnicianId());
        return Result.success();
    }
}
