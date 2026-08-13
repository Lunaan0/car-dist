package com.ruoyi.backend.controller.app.store;

import com.ruoyi.backend.entity.dto.SalesmanOrderQueryDTO;
import com.ruoyi.backend.entity.dto.StoreAccessoryOrderAssignDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianAssignDTO;
import com.ruoyi.backend.service.SalesmanOrderService;
import com.ruoyi.backend.entity.dto.StoreServiceOrderQueryDTO;
import com.ruoyi.backend.service.StoreOrderCenterService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import jakarta.servlet.http.HttpServletResponse;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 门店端订单接口：查看本门店全量订单，区别于业务员端的个人归属订单。 */
@Tag(name = "StoreOrder", description = "App 门店端订单查询接口")
@RestController
@RequestMapping("/app/store/orders")
@RequiredArgsConstructor
public class StoreOrderController {

    private final SalesmanOrderService salesmanOrderService;
    private final StoreOrderCenterService storeOrderCenterService;

    @Operation(summary = "查询本门店购车订单", description = "仅门店账号可查询当前绑定门店的全部购车订单。")
    @GetMapping("/cars")
    public AjaxResult listCarOrders(@Valid SalesmanOrderQueryDTO queryDTO) {
        return AjaxResult.success(salesmanOrderService.listCarOrdersForStore(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询本门店购车订单详情", description = "仅返回当前绑定门店内的购车订单详情。")
    @GetMapping("/cars/{orderId}")
    public AjaxResult carOrderDetail(@PathVariable Long orderId) {
        return AjaxResult.success(salesmanOrderService.getCarOrderDetailForStore(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "查询本门店配件订单", description = "仅门店账号可查询当前绑定门店的全部配件订单。")
    @GetMapping("/accessories")
    public AjaxResult listAccessoryOrders(@Valid SalesmanOrderQueryDTO queryDTO) {
        return AjaxResult.success(salesmanOrderService.listAccessoryOrdersForStore(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询本门店配件订单详情", description = "仅返回当前绑定门店内的配件订单详情。")
    @GetMapping("/accessories/{orderId}")
    public AjaxResult accessoryOrderDetail(@PathVariable Long orderId) {
        return AjaxResult.success(salesmanOrderService.getAccessoryOrderDetailForStore(getRequiredDistUserId(), orderId));
    }

    @Log(title = "门店配件订单", businessType = BusinessType.EXPORT)
    @Operation(summary = "导出配件订单", description = "导出当前门店可见的单张配件订单及其配件明细，每个配件明细单独占一行。")
    @GetMapping("/accessories/{orderId}/export")
    public void exportAccessoryOrder(@PathVariable Long orderId, HttpServletResponse response) {
        new ExcelUtil<>(com.ruoyi.backend.entity.vo.StoreAccessoryOrderExportVO.class).exportExcel(response,
            salesmanOrderService.listAccessoryOrderExportForStore(getRequiredDistUserId(), orderId), "配件订单");
    }

    @Operation(summary = "分配未归属配件订单", description = "仅可将当前门店尚未归属业务员的配件订单分配给本门店有效业务员。")
    @PostMapping("/accessories/{orderId}/assign")
    public AjaxResult assignAccessoryOrder(@PathVariable Long orderId,
                                            @Valid @RequestBody StoreAccessoryOrderAssignDTO assignDTO) {
        salesmanOrderService.assignUnassignedAccessoryOrderForStore(getRequiredDistUserId(), orderId, assignDTO);
        return AjaxResult.success();
    }

    @Operation(summary = "取消本门店配件订单", description = "仅允许取消本门店尚未付款的配件订单。")
    @PostMapping("/accessories/{orderId}/cancel")
    public AjaxResult cancelAccessoryOrder(@PathVariable Long orderId) {
        salesmanOrderService.cancelAccessoryOrderForStore(getRequiredDistUserId(), orderId);
        return AjaxResult.success();
    }

    @Operation(summary = "查询本门店售后订单", description = "返回下单用户所归属业务员属于当前门店的保养订单；不依赖收益台账或结算状态，支持分页、关键词和订单状态筛选。")
    @GetMapping("/after-sales")
    public AjaxResult listAfterSaleCases(@Valid StoreServiceOrderQueryDTO queryDTO) {
        return AjaxResult.success(storeOrderCenterService.listAfterSaleOrders(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询本门店售后订单详情", description = "返回售后案件或收益关联保养订单的客户、履约订单与进度数据；仅可查询当前门店归属的记录。")
    @GetMapping("/after-sales/{caseId}")
    public AjaxResult afterSaleCaseDetail(@PathVariable Long caseId,
                                          @RequestParam(required = false) String recordType) {
        if ("maintenance".equalsIgnoreCase(recordType)) {
            return AjaxResult.success(storeOrderCenterService.getMaintenanceAfterSaleOrderDetail(getRequiredDistUserId(), caseId));
        }
        return AjaxResult.success(storeOrderCenterService.getAfterSaleCaseDetail(getRequiredDistUserId(), caseId));
    }

    @Operation(summary = "查询保养工单可指派技师", description = "仅当当前门店可见的保养工单仍处于待接单且尚未被技师承接时，返回审核通过、可接单并满足服务技能要求的技师。")
    @GetMapping("/after-sales/{orderId}/technicians")
    public AjaxResult maintenanceTechnicianCandidates(@PathVariable Long orderId,
                                                      @RequestParam String recordType) {
        requireMaintenanceRecordType(recordType);
        return AjaxResult.success(storeOrderCenterService.listMaintenanceTechnicianCandidates(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "指派保养工单技师", description = "仅允许当前门店对待接单且未被承接的保养工单指派符合审核、接单状态和服务技能要求的技师。")
    @PostMapping("/after-sales/{orderId}/assign-technician")
    public AjaxResult assignMaintenanceTechnician(@PathVariable Long orderId, @RequestParam String recordType,
                                                  @Valid @RequestBody ServiceTechnicianAssignDTO assignDTO) {
        requireMaintenanceRecordType(recordType);
        storeOrderCenterService.assignMaintenanceTechnician(getRequiredDistUserId(), orderId, assignDTO.getTechnicianId());
        return AjaxResult.success();
    }

    @Log(title = "门店保养工单", businessType = BusinessType.EXPORT)
    @Operation(summary = "导出保养工单", description = "导出当前门店可见的单张保养工单，包含客户、预约、服务项目、技师和完成信息。")
    @GetMapping("/after-sales/{orderId}/export")
    public void exportMaintenanceWorkOrder(@PathVariable Long orderId, @RequestParam String recordType,
                                           HttpServletResponse response) {
        requireMaintenanceRecordType(recordType);
        new ExcelUtil<>(com.ruoyi.backend.entity.vo.StoreMaintenanceWorkOrderExportVO.class).exportExcel(response,
            storeOrderCenterService.listMaintenanceWorkOrderExport(getRequiredDistUserId(), orderId), "保养工单");
    }

    private void requireMaintenanceRecordType(String recordType) {
        if (!"maintenance".equalsIgnoreCase(recordType)) {
            throw new com.ruoyi.common.exception.ServiceException("当前操作仅支持保养工单");
        }
    }

    @Operation(summary = "查询本门店救援工单", description = "仅返回已指派给当前门店技师的救援工单，支持分页、关键词和工单状态筛选。")
    @GetMapping("/rescue")
    public AjaxResult listRescueOrders(@Valid StoreServiceOrderQueryDTO queryDTO) {
        return AjaxResult.success(storeOrderCenterService.listRescueOrders(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询本门店救援工单详情", description = "返回救援订单、进度记录、客户和已指派技师的原始记录；仅可查询已指派给当前门店技师的工单。")
    @GetMapping("/rescue/{orderId}")
    public AjaxResult rescueOrderDetail(@PathVariable Long orderId) {
        return AjaxResult.success(storeOrderCenterService.getRescueOrderDetail(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "查询救援工单可指派技师", description = "仅当当前门店可见的救援工单仍待确认且尚未被技师承接时，返回审核通过、可接单并满足服务技能要求的技师。")
    @GetMapping("/rescue/{orderId}/technicians")
    public AjaxResult rescueTechnicianCandidates(@PathVariable Long orderId) {
        return AjaxResult.success(storeOrderCenterService.listRescueTechnicianCandidates(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "指派救援工单技师", description = "仅允许当前门店对待确认且未被承接的救援工单指派符合审核、接单状态和服务技能要求的技师。")
    @PostMapping("/rescue/{orderId}/assign-technician")
    public AjaxResult assignRescueTechnician(@PathVariable Long orderId,
                                             @Valid @RequestBody ServiceTechnicianAssignDTO assignDTO) {
        storeOrderCenterService.assignRescueTechnician(getRequiredDistUserId(), orderId, assignDTO.getTechnicianId());
        return AjaxResult.success();
    }

    @Log(title = "门店救援工单", businessType = BusinessType.EXPORT)
    @Operation(summary = "导出救援工单", description = "导出当前门店可见的单张救援工单，包含客户、故障、地址、技师和完成信息。")
    @GetMapping("/rescue/{orderId}/export")
    public void exportRescueWorkOrder(@PathVariable Long orderId, HttpServletResponse response) {
        new ExcelUtil<>(com.ruoyi.backend.entity.vo.StoreRescueWorkOrderExportVO.class).exportExcel(response,
            storeOrderCenterService.listRescueWorkOrderExport(getRequiredDistUserId(), orderId), "救援工单");
    }
}
