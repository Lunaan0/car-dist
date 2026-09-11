package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.ServiceOrderPageDTO;
import com.ruoyi.backend.entity.vo.ServiceOrderVO;
import com.ruoyi.backend.service.ServiceOrderCenterService;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 后台统一查询配件、充电、维保和救援订单。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-admin/service-order")
public class DistServiceOrderCenterController {
    private final ServiceOrderCenterService serviceOrderCenterService;
    @PreAuthorize("@ss.hasPermi('dist:service-order:list')")
    @GetMapping("/list") public Result<IPage<ServiceOrderVO>> list(ServiceOrderPageDTO dto) { return Result.success(serviceOrderCenterService.list(dto)); }
    @PreAuthorize("@ss.hasPermi('dist:service-order:query')")
    @GetMapping("/{orderType}/{id}") public Result<ServiceOrderVO> detail(@PathVariable String orderType, @PathVariable Long id) { return Result.success(serviceOrderCenterService.getDetail(orderType, id)); }

    @PreAuthorize("@ss.hasPermi('dist:service-order:edit')")
    @PutMapping("/accessory/{id}/next-status")
    public Result<ServiceOrderVO> advanceAccessoryOrderStatus(@PathVariable Long id) {
        return Result.success(serviceOrderCenterService.advanceAccessoryOrderStatus(id));
    }

    /** 保留旧路径，避免已发布管理端在升级期间调用失败；语义已收敛为单步推进。 */
    @PreAuthorize("@ss.hasPermi('dist:service-order:edit')")
    @PutMapping("/accessory/{id}/complete")
    public Result<Void> completeAccessoryFulfillment(@PathVariable Long id) {
        serviceOrderCenterService.completeAccessoryFulfillment(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:service-order:edit')")
    @PutMapping("/maintenance/{id}/next-status")
    public Result<ServiceOrderVO> advanceMaintenanceOrderStatus(@PathVariable Long id) {
        return Result.success(serviceOrderCenterService.advanceMaintenanceOrderStatus(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:service-order:edit')")
    @PutMapping("/rescue/{id}/next-status")
    public Result<ServiceOrderVO> advanceRescueOrderStatus(@PathVariable Long id) {
        return Result.success(serviceOrderCenterService.advanceRescueOrderStatus(
            id, SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    /**
     * 隐藏仅写入后台可见性标记，订单明细和金额记录继续保留，满足财务审计与历史追溯需求。
     */
    @PreAuthorize("@ss.hasPermi('dist:service-order:remove')")
    @Log(title = "隐藏服务订单", businessType = BusinessType.UPDATE)
    @DeleteMapping("/{orderType}/{id}")
    public Result<Void> delete(@PathVariable String orderType, @PathVariable Long id) {
        serviceOrderCenterService.softDelete(orderType, id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:service-order:remove')")
    @Log(title = "恢复服务订单显示", businessType = BusinessType.UPDATE)
    @PutMapping("/{orderType}/{id}/restore")
    public Result<Void> restore(@PathVariable String orderType, @PathVariable Long id) {
        serviceOrderCenterService.restore(orderType, id);
        return Result.success();
    }
}
