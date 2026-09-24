package com.ruoyi.server.controller.backend;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.OrderPageDTO;
import com.ruoyi.server.entity.dto.OrderPaymentConfirmDTO;
import com.ruoyi.server.entity.dto.OrderServiceFeeUpdateDTO;
import com.ruoyi.server.entity.dto.OrderActualFeeUpdateDTO;
import com.ruoyi.server.entity.dto.OrderDeliveryConfirmDTO;
import com.ruoyi.server.entity.dto.OrderDeliveryDraftDTO;
import com.ruoyi.server.entity.vo.OrderDeliveryMaterialVO;
import com.ruoyi.server.entity.vo.OrderDeliveryVO;
import com.ruoyi.server.entity.dto.OrderDepositAmountUpdateDTO;
import com.ruoyi.server.entity.dto.OrderFinalFeeSaveDTO;
import com.ruoyi.server.entity.dto.OrderCostSnapshotSaveDTO;
import com.ruoyi.server.entity.dto.OrderContractFeeQuoteDTO;
import com.ruoyi.server.entity.vo.OrderDetailVo;
import com.ruoyi.server.entity.vo.OrderCostSnapshotVO;
import com.ruoyi.server.entity.vo.OrderDeliveryEmployeeOptionVO;
import com.ruoyi.server.entity.vo.OrderManagePageVo;
import com.ruoyi.server.service.IOrderService;
import com.ruoyi.server.service.IDistDepartmentTaskService;
import com.ruoyi.server.service.OrderDeliveryService;
import com.ruoyi.server.entity.domain.OrderDepartmentTask;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/order")
@RequiredArgsConstructor
public class OrderController
{
    private final IOrderService orderService;
    private final IDistDepartmentTaskService orderDepartmentTaskService;
    private final OrderDeliveryService orderDeliveryService;

    @PreAuthorize("@ss.hasPermi('order:list')")
    @PostMapping("/list")
    public Result<IPage<OrderManagePageVo>> list(@RequestBody OrderPageDTO pageDTO)
    {
        IPage<OrderManagePageVo> result = orderService.listPage(pageDTO);
        return Result.success(result);
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "隐藏购车订单", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/admin-hide")
    public Result<Void> hideAdminOrder(@PathVariable Long id) {
        orderService.hideAdminOrder(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "恢复购车订单显示", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/admin-restore")
    public Result<Void> restoreAdminOrder(@PathVariable Long id) {
        orderService.restoreAdminOrder(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:query')")
    @GetMapping("/{id}")
    public Result<OrderDetailVo> detail(@PathVariable Long id)
    {
        OrderDetailVo vo = orderService.getDetail(id);
        return Result.success(vo);
    }

    @PreAuthorize("@ss.hasPermi('order:query')")
    @GetMapping("/{id}/department-tasks")
    public Result<List<OrderDepartmentTask>> departmentTasks(@PathVariable Long id)
    {
        return Result.success(orderDepartmentTaskService.listAdminOrderTasks(id));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单领取", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/claim")
    public Result<Void> claim(@PathVariable Long id, @Validated @RequestBody(required = false) OrderContractFeeQuoteDTO quote)
    {
        orderService.claimOrder(id, quote);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单交付服务费", businessType = BusinessType.UPDATE)
    @PutMapping("/service-fee")
    public Result<Void> updateServiceFee(@Validated @RequestBody OrderServiceFeeUpdateDTO dto) {
        orderService.updateServiceFee(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单落地费用", businessType = BusinessType.UPDATE)
    @PutMapping("/actual-fees")
    public Result<Void> updateActualFees(@Validated @RequestBody OrderActualFeeUpdateDTO dto) {
        orderService.updateActualFees(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "保存新车订单最终费用", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/final-fees")
    public Result<OrderDetailVo> saveFinalFees(@PathVariable Long id,
                                               @Validated @RequestBody OrderFinalFeeSaveDTO dto) {
        return Result.success(orderService.saveFinalFees(id, dto));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "确认新车订单最终费用", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/final-fees/confirm")
    public Result<OrderDetailVo> confirmFinalFees(@PathVariable Long id,
                                                  @Validated @RequestBody OrderFinalFeeSaveDTO dto) {
        return Result.success(orderService.confirmFinalFees(id, dto));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "保存购车订单直接成本", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/costs")
    public Result<OrderCostSnapshotVO> saveCostSnapshot(@PathVariable Long id,
                                                          @Validated @RequestBody OrderCostSnapshotSaveDTO dto) {
        return Result.success(orderService.saveCostSnapshot(id, dto));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单定金确认", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/deposit-amount")
    public Result<Void> updateDepositAmount(@PathVariable Long id,
                                            @Validated @RequestBody OrderDepositAmountUpdateDTO dto) {
        dto.setId(id);
        orderService.updateDepositAmount(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单确认收款", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/payment/confirm")
    public Result<Void> confirmPayment(@PathVariable Long id, @Validated @RequestBody OrderPaymentConfirmDTO dto) {
        dto.setId(id);
        orderService.confirmPayment(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "新车订单分配实车", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/vehicle/allocate")
    public Result<Void> allocateVehicle(@PathVariable Long id) {
        orderService.allocateVehicle(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "释放购车订单车辆", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/vehicle/release")
    public Result<Void> releaseVehicle(@PathVariable Long id,
                                       @RequestParam(required = false) String reason) {
        orderService.releaseVehicleReservation(id, reason);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "取消未确认定金购车订单", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/cancel-before-deposit-confirmation")
    public Result<Void> cancelBeforeDepositConfirmation(@PathVariable Long id,
                                                         @RequestParam String reason) {
        orderService.cancelBeforeDepositConfirmation(id, reason);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "退定金并取消购车订单", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/refund-deposit-and-cancel")
    public Result<Void> refundDepositAndCancel(@PathVariable Long id,
                                                @RequestParam String reason) {
        orderService.refundDepositAndCancel(id, reason);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "提交新车交付确认", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/delivery")
    public Result<Void> submitDelivery(@PathVariable Long id) {
        orderDeliveryService.submitAdmin(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:query')")
    @GetMapping("/{id}/delivery-record")
    public Result<OrderDeliveryVO> deliveryRecord(@PathVariable Long id) {
        return Result.success(orderDeliveryService.getForAdmin(id));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @PutMapping("/{id}/delivery/draft")
    public Result<OrderDeliveryVO> saveDeliveryDraft(@PathVariable Long id,
                                                       @Validated @RequestBody OrderDeliveryDraftDTO dto) {
        return Result.success(orderDeliveryService.saveAdminDraft(id, dto));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @Log(title = "创建新车交付整改版本", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/delivery/rectification-draft")
    public Result<OrderDeliveryVO> createDeliveryRectificationDraft(@PathVariable Long id) {
        return Result.success(orderDeliveryService.createAdminRectificationDraft(id));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @PostMapping(value = "/{id}/delivery/materials", consumes = "multipart/form-data")
    public Result<OrderDeliveryMaterialVO> uploadDeliveryMaterial(@PathVariable Long id,
                                                                    @RequestParam String materialType,
                                                                    @RequestParam(required = false) String materialName,
                                                                    @RequestPart("file") MultipartFile file) {
        return Result.success(orderDeliveryService.uploadAdminMaterial(id, materialType, materialName, file));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @DeleteMapping("/{id}/delivery/materials/{materialId}")
    public Result<Void> deleteDeliveryMaterial(@PathVariable Long id, @PathVariable Long materialId) {
        orderDeliveryService.deleteAdminMaterial(id, materialId);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('order:query')")
    @GetMapping("/{id}/delivery/materials/{materialId}/preview")
    public Result<String> previewDeliveryMaterial(@PathVariable Long id, @PathVariable Long materialId) {
        return Result.success(orderDeliveryService.previewForAdmin(id, materialId));
    }

    @PreAuthorize("@ss.hasPermi('order:edit')")
    @GetMapping("/{id}/delivery-employees")
    public Result<List<OrderDeliveryEmployeeOptionVO>> deliveryEmployees(@PathVariable Long id) {
        return Result.success(orderService.listDeliveryEmployeeOptions(id));
    }
}
