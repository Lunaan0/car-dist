package com.ruoyi.server.controller.app.store;

import com.ruoyi.server.entity.dto.SalesmanOrderQueryDTO;
import com.ruoyi.server.entity.dto.StoreAccessoryOrderAssignDTO;
import com.ruoyi.server.entity.dto.ServiceTechnicianAssignDTO;
import com.ruoyi.server.entity.dto.OrderDeliveryDraftDTO;
import com.ruoyi.server.entity.dto.OrderDepositAmountUpdateDTO;
import com.ruoyi.server.entity.dto.StoreCarGiftOptionQueryDTO;
import com.ruoyi.server.entity.dto.StoreCarOrderGiftBatchSaveDTO;
import com.ruoyi.server.entity.dto.ServiceOrderCancelDTO;
import com.ruoyi.server.entity.vo.OrderDeliveryMaterialVO;
import com.ruoyi.server.entity.vo.OrderDeliveryEmployeeOptionVO;
import com.ruoyi.server.entity.vo.OrderDeliveryVO;
import com.ruoyi.server.entity.vo.StoreCarOrderExportVO;
import com.ruoyi.server.service.SalesmanOrderService;
import com.ruoyi.server.entity.dto.StoreServiceOrderQueryDTO;
import com.ruoyi.server.service.StoreOrderCenterService;
import com.ruoyi.server.service.OrderDeliveryService;
import com.ruoyi.server.service.VehicleArchiveService;
import com.ruoyi.server.service.IOrderService;
import com.ruoyi.server.service.CarOrderGiftService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import jakarta.servlet.http.HttpServletResponse;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/** 门店端订单接口：查看本门店全量订单，区别于业务员端的个人归属订单。 */
@Tag(name = "StoreOrder", description = "App 门店端订单查询接口")
@RestController
@RequestMapping("/app/store/orders")
@RequiredArgsConstructor
public class StoreOrderController {

    private final SalesmanOrderService salesmanOrderService;
    private final StoreOrderCenterService storeOrderCenterService;
    private final OrderDeliveryService orderDeliveryService;
    private final VehicleArchiveService vehicleArchiveService;
    private final IOrderService orderService;
    private final CarOrderGiftService carOrderGiftService;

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

    @Log(title = "门店购车订单", businessType = BusinessType.EXPORT)
    @Operation(summary = "导出购车订单", description = "导出当前门店可见的单张购车订单基础信息、车辆信息和费用明细。")
    @GetMapping("/cars/{orderId}/export")
    public void exportCarOrder(@PathVariable Long orderId, HttpServletResponse response) {
        new ExcelUtil<>(StoreCarOrderExportVO.class).exportExcel(response,
            salesmanOrderService.listCarOrderExportForStore(getRequiredDistUserId(), orderId), "购车订单");
    }

    @Operation(summary = "确认门店购车订单定金", description = "仅允许当前门店在后台待确认阶段设置购车定金金额，成功后订单进入待支付定金阶段。")
    @Log(title = "门店购车订单定金确认", businessType = BusinessType.UPDATE)
    @PutMapping("/cars/{orderId}/deposit-amount")
    public AjaxResult updateDepositAmount(@PathVariable Long orderId,
                                          @Valid @RequestBody OrderDepositAmountUpdateDTO dto) {
        dto.setId(orderId);
        orderService.updateDepositAmountForStore(getRequiredDistUserId(), dto);
        return AjaxResult.success();
    }

    @Operation(summary = "查询订单配套礼品", description = "返回当前门店购车订单已登记的礼品快照和发放状态。")
    @GetMapping("/cars/{orderId}/gifts")
    public AjaxResult gifts(@PathVariable Long orderId) {
        salesmanOrderService.assertStoreOrder(getRequiredDistUserId(), orderId);
        return AjaxResult.success(carOrderGiftService.listPublicByOrderId(orderId));
    }

    @Operation(summary = "查询门店可选汽车配套礼品", description = "仅返回当前门店订单可配置的启用礼品目录。")
    @GetMapping("/cars/{orderId}/gift-options")
    public AjaxResult giftOptions(@PathVariable Long orderId, @Valid StoreCarGiftOptionQueryDTO queryDTO) {
        return AjaxResult.success(carOrderGiftService.listStoreGiftOptions(getRequiredDistUserId(), orderId, queryDTO));
    }

    @Operation(summary = "设置订单汽车配套礼品", description = "同步当前订单待发放礼品清单，已发放礼品不会被修改或删除。")
    @PutMapping("/cars/{orderId}/gifts")
    public AjaxResult syncGifts(@PathVariable Long orderId,
                                @Valid @RequestBody StoreCarOrderGiftBatchSaveDTO dto) {
        return AjaxResult.success(carOrderGiftService.syncForStore(getRequiredDistUserId(), orderId, dto));
    }

    @Operation(summary = "查询本门店订单车辆档案", description = "仅返回合同、发票、保险、牌证和交车等业务资料，不下发金融、审批和抵押资料。")
    @GetMapping("/cars/{orderId}/vehicle-archive")
    public AjaxResult vehicleArchive(@PathVariable Long orderId) {
        return AjaxResult.success(vehicleArchiveService.getStoreDetail(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "预览本门店订单车辆档案附件", description = "返回经过订单、门店和资料来源校验的短时签名地址。")
    @GetMapping("/cars/{orderId}/vehicle-archive/files/preview")
    public AjaxResult previewVehicleArchive(@PathVariable Long orderId, @RequestParam String sourceKey) {
        return AjaxResult.success(vehicleArchiveService.previewStore(getRequiredDistUserId(), orderId, sourceKey));
    }

    @Operation(summary = "读取本门店车辆档案附件", description = "校验订单归属和资料来源后，经 App 服务域名返回私有附件内容。")
    @GetMapping("/cars/{orderId}/vehicle-archive/files/content/archive.{extension}")
    public void vehicleArchiveFileContent(@PathVariable Long orderId,
                                          @PathVariable String extension,
                                          @RequestParam String sourceKey,
                                          HttpServletResponse response) throws java.io.IOException {
        if (extension == null || !extension.matches("(?i)[a-z0-9]{1,10}")) {
            throw new ServiceException("档案文件格式参数无效");
        }

        VehicleArchiveService.TemporaryArchiveFile file = vehicleArchiveService.downloadStorePreviewFile(
            getRequiredDistUserId(), orderId, sourceKey);
        Path temporaryFile = file.path();
        try {
            response.setContentType(file.contentType() == null ? "application/octet-stream" : file.contentType());
            // URL 与响应头都保留扩展名，部分 Android 文档查看器会据此选择解码器。
            response.setHeader("Content-Disposition", "inline; filename=\"vehicle-archive." + extension + "\"");
            response.setHeader("Cache-Control", "private, no-store");
            response.setHeader("X-Content-Type-Options", "nosniff");
            response.setContentLengthLong(Files.size(temporaryFile));
            try (InputStream inputStream = Files.newInputStream(temporaryFile)) {
                inputStream.transferTo(response.getOutputStream());
                response.flushBuffer();
            }
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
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

    @Operation(summary = "查询配件订单可指派技师", description = "返回当前门店已付款且尚未指派的配件订单可用技师。")
    @GetMapping("/accessories/{orderId}/technicians")
    public AjaxResult accessoryOrderTechnicians(@PathVariable Long orderId) {
        return AjaxResult.success(salesmanOrderService.listAccessoryTechnicianCandidatesForStore(
            getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "查询交车资料", description = "门店仅能查看本门店订单的当前交车资料状态。")
    @GetMapping("/cars/{orderId}/delivery")
    public AjaxResult delivery(@PathVariable Long orderId) {
        return AjaxResult.success(orderDeliveryService.getForStore(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "查询交车工作人员", description = "仅返回当前订单门店中具有有效正式任职关系的员工。")
    @GetMapping("/cars/{orderId}/delivery-employees")
    public AjaxResult deliveryEmployees(@PathVariable Long orderId) {
        java.util.List<OrderDeliveryEmployeeOptionVO> employees = orderDeliveryService
            .listDeliveryEmployeeOptionsForStore(getRequiredDistUserId(), orderId);
        return AjaxResult.success(employees);
    }

    @Operation(summary = "保存交车资料草稿", description = "登记实际交车时间和交车工作人员；资料可在草稿状态继续上传。")
    @PutMapping("/cars/{orderId}/delivery/draft")
    public AjaxResult saveDeliveryDraft(@PathVariable Long orderId, @Valid @RequestBody OrderDeliveryDraftDTO dto) {
        return AjaxResult.success(orderDeliveryService.saveStoreDraft(getRequiredDistUserId(), orderId, dto));
    }

    @Operation(summary = "创建交车整改草稿", description = "客户退回后复制上一轮交车信息和资料，创建新的可编辑整改版本；重复请求返回已创建的草稿。")
    @PostMapping("/cars/{orderId}/delivery/rectification-draft")
    public AjaxResult createDeliveryRectificationDraft(@PathVariable Long orderId) {
        return AjaxResult.success(orderDeliveryService.createStoreRectificationDraft(
            getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "上传交车资料", description = "支持提车照片、视频、交车确认书和自定义资料，文件写入订单私有目录。")
    @PostMapping(value = "/cars/{orderId}/delivery/materials", consumes = "multipart/form-data")
    public AjaxResult uploadDeliveryMaterial(@PathVariable Long orderId, @RequestParam String materialType,
                                             @RequestParam(required = false) String materialName,
                                             @RequestPart("file") MultipartFile file) {
        OrderDeliveryMaterialVO material = orderDeliveryService.uploadStoreMaterial(getRequiredDistUserId(), orderId,
            materialType, materialName, file);
        return AjaxResult.success(material);
    }

    @Operation(summary = "删除交车资料", description = "仅当前草稿可删除资料；历史提交版本不会被修改。")
    @DeleteMapping("/cars/{orderId}/delivery/materials/{materialId}")
    public AjaxResult deleteDeliveryMaterial(@PathVariable Long orderId, @PathVariable Long materialId) {
        orderDeliveryService.deleteStoreMaterial(getRequiredDistUserId(), orderId, materialId);
        return AjaxResult.success();
    }

    @Operation(summary = "提交客户确认", description = "提交后资料冻结，等待订单客户在 App 确认提车。")
    @PostMapping("/cars/{orderId}/delivery/submit")
    public AjaxResult submitDelivery(@PathVariable Long orderId) {
        orderDeliveryService.submitStore(getRequiredDistUserId(), orderId);
        return AjaxResult.success();
    }

    @Operation(summary = "预览交车资料", description = "门店仅可获取本门店订单资料的短时预览地址。")
    @GetMapping("/cars/{orderId}/delivery/materials/{materialId}/preview")
    public AjaxResult previewDeliveryMaterial(@PathVariable Long orderId, @PathVariable Long materialId) {
        return AjaxResult.success(orderDeliveryService.previewForStore(getRequiredDistUserId(), orderId, materialId));
    }

    @Operation(summary = "读取门店订单交车资料", description = "校验本门店订单和资料归属后，经 App 服务域名返回私有文件内容。")
    @GetMapping("/cars/{orderId}/delivery/materials/{materialId}/content/{extension}")
    public void deliveryMaterialContent(@PathVariable Long orderId,
                                        @PathVariable Long materialId,
                                        @PathVariable String extension,
                                        HttpServletResponse response) throws java.io.IOException {
        if (extension == null || !extension.matches("(?i)[a-z0-9]{1,10}")) {
            throw new ServiceException("交车资料格式参数无效");
        }

        OrderDeliveryService.TemporaryDeliveryFile file = orderDeliveryService.downloadForStore(
            getRequiredDistUserId(), orderId, materialId);
        Path temporaryFile = file.path();
        try {
            response.setContentType(file.contentType() == null ? "application/octet-stream" : file.contentType());
            response.setHeader("Content-Disposition", "inline; filename=\"delivery-material." + extension + "\"");
            response.setHeader("Cache-Control", "private, no-store");
            response.setHeader("X-Content-Type-Options", "nosniff");
            response.setContentLengthLong(Files.size(temporaryFile));
            try (InputStream inputStream = Files.newInputStream(temporaryFile)) {
                inputStream.transferTo(response.getOutputStream());
                response.flushBuffer();
            }
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    @Log(title = "门店配件订单", businessType = BusinessType.EXPORT)
    @Operation(summary = "导出配件订单", description = "导出当前门店可见的单张配件订单及其配件明细，每个配件明细单独占一行。")
    @GetMapping("/accessories/{orderId}/export")
    public void exportAccessoryOrder(@PathVariable Long orderId, HttpServletResponse response) {
        new ExcelUtil<>(com.ruoyi.server.entity.vo.StoreAccessoryOrderExportVO.class).exportExcel(response,
            salesmanOrderService.listAccessoryOrderExportForStore(getRequiredDistUserId(), orderId), "配件订单");
    }

    @Operation(summary = "分配未归属配件订单", description = "仅可将当前门店尚未归属业务员的配件订单分配给本门店有效业务员。")
    @PostMapping("/accessories/{orderId}/assign")
    public AjaxResult assignAccessoryOrder(@PathVariable Long orderId,
                                            @Valid @RequestBody StoreAccessoryOrderAssignDTO assignDTO) {
        salesmanOrderService.assignUnassignedAccessoryOrderForStore(getRequiredDistUserId(), orderId, assignDTO);
        return AjaxResult.success();
    }

    @Operation(summary = "为配件订单指派技师", description = "仅可为当前门店已付款且尚未指派技师的配件订单指定服务技师。")
    @PostMapping("/accessories/{orderId}/assign-technician")
    public AjaxResult assignAccessoryTechnician(@PathVariable Long orderId,
                                                 @Valid @RequestBody ServiceTechnicianAssignDTO assignDTO) {
        salesmanOrderService.assignAccessoryTechnicianForStore(getRequiredDistUserId(), orderId,
            assignDTO.getTechnicianId());
        return AjaxResult.success();
    }

    @Operation(summary = "提醒配件订单技师", description = "提醒已指派但尚未确认接单的配件技师，服务端按频控规则处理。")
    @PostMapping("/accessories/{orderId}/remind-technician")
    public AjaxResult remindAccessoryTechnician(@PathVariable Long orderId) {
        storeOrderCenterService.remindAccessoryTechnician(getRequiredDistUserId(), orderId);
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

    @Operation(summary = "推进本门店保养工单", description = "按后台状态机将当前保养工单推进一个节点，状态和技师由服务端再次校验。")
    @PutMapping("/after-sales/{orderId}/next-status")
    public AjaxResult advanceMaintenanceOrder(@PathVariable Long orderId, @RequestParam String recordType,
                                              @RequestParam String expectedStatus) {
        requireMaintenanceRecordType(recordType);
        storeOrderCenterService.advanceMaintenanceOrder(getRequiredDistUserId(), orderId, expectedStatus);
        return AjaxResult.success();
    }

    @Operation(summary = "提醒保养技师确认接单", description = "仅允许门店提醒状态为待接单且已指派、尚未确认接单的技师；提醒不会代替技师改变订单状态，五分钟内不可重复发送。")
    @PostMapping("/after-sales/{orderId}/remind-technician")
    public AjaxResult remindMaintenanceTechnician(@PathVariable Long orderId, @RequestParam String recordType) {
        requireMaintenanceRecordType(recordType);
        storeOrderCenterService.remindMaintenanceTechnician(getRequiredDistUserId(), orderId);
        return AjaxResult.success();
    }

    @Operation(summary = "取消本门店保养工单", description = "仅允许取消待接单且尚未指派技师的保养工单，并记录取消原因。")
    @PostMapping("/after-sales/{orderId}/cancel")
    public AjaxResult cancelMaintenanceOrder(@PathVariable Long orderId, @RequestParam String recordType,
                                              @Valid @RequestBody ServiceOrderCancelDTO cancelDTO) {
        requireMaintenanceRecordType(recordType);
        storeOrderCenterService.cancelMaintenanceOrder(getRequiredDistUserId(), orderId, cancelDTO.getReason());
        return AjaxResult.success();
    }

    @Log(title = "门店保养工单", businessType = BusinessType.EXPORT)
    @Operation(summary = "导出保养工单", description = "导出当前门店可见的单张保养工单，包含客户、预约、服务项目、技师和完成信息。")
    @GetMapping("/after-sales/{orderId}/export")
    public void exportMaintenanceWorkOrder(@PathVariable Long orderId, @RequestParam String recordType,
                                           HttpServletResponse response) {
        requireMaintenanceRecordType(recordType);
        new ExcelUtil<>(com.ruoyi.server.entity.vo.StoreMaintenanceWorkOrderExportVO.class).exportExcel(response,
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

    @Operation(summary = "推进本门店救援工单", description = "按后台状态机将当前救援工单推进一个节点，状态和技师由服务端再次校验。")
    @PutMapping("/rescue/{orderId}/next-status")
    public AjaxResult advanceRescueOrder(@PathVariable Long orderId, @RequestParam String expectedStatus) {
        storeOrderCenterService.advanceRescueOrder(getRequiredDistUserId(), orderId, expectedStatus);
        return AjaxResult.success();
    }

    @Operation(summary = "提醒救援技师确认接单", description = "仅允许门店提醒待确认且已指派、尚未确认接单的技师；提醒不会代替技师改变订单状态，五分钟内不可重复发送。")
    @PostMapping("/rescue/{orderId}/remind-technician")
    public AjaxResult remindRescueTechnician(@PathVariable Long orderId) {
        storeOrderCenterService.remindRescueTechnician(getRequiredDistUserId(), orderId);
        return AjaxResult.success();
    }

    @Operation(summary = "取消本门店救援工单", description = "仅允许取消待确认且尚未指派技师的救援工单，并记录取消原因。")
    @PostMapping("/rescue/{orderId}/cancel")
    public AjaxResult cancelRescueOrder(@PathVariable Long orderId,
                                        @Valid @RequestBody ServiceOrderCancelDTO cancelDTO) {
        storeOrderCenterService.cancelRescueOrder(getRequiredDistUserId(), orderId, cancelDTO.getReason());
        return AjaxResult.success();
    }

    @Log(title = "门店救援工单", businessType = BusinessType.EXPORT)
    @Operation(summary = "导出救援工单", description = "导出当前门店可见的单张救援工单，包含客户、故障、地址、技师和完成信息。")
    @GetMapping("/rescue/{orderId}/export")
    public void exportRescueWorkOrder(@PathVariable Long orderId, HttpServletResponse response) {
        new ExcelUtil<>(com.ruoyi.server.entity.vo.StoreRescueWorkOrderExportVO.class).exportExcel(response,
            storeOrderCenterService.listRescueWorkOrderExport(getRequiredDistUserId(), orderId), "救援工单");
    }
}
