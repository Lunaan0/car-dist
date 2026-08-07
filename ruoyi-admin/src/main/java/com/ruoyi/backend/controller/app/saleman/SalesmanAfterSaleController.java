package com.ruoyi.backend.controller.app.saleman;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.SalesmanAfterSaleCaseQueryDTO;
import com.ruoyi.backend.entity.dto.SalesmanAfterSaleFollowRecordCreateDTO;
import com.ruoyi.backend.entity.dto.SalesmanAfterSaleReminderQueryDTO;
import com.ruoyi.backend.entity.dto.SalesmanAfterSaleWorkOrderQueryDTO;
import com.ruoyi.backend.entity.vo.SalesmanAfterSaleCaseVO;
import com.ruoyi.backend.entity.vo.SalesmanAfterSaleWorkOrderVO;
import com.ruoyi.backend.service.SalesmanAfterSaleService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 业务员端成交客户售后跟进接口，不承担救援或维保履约操作。 */
@Tag(name = "SalesmanAfterSale", description = "App 业务员端客户售后跟进原始数据接口")
@RestController
@RequestMapping("/app/salesman/after-sale")
@RequiredArgsConstructor
public class SalesmanAfterSaleController {

    private final SalesmanAfterSaleService salesmanAfterSaleService;

    @Operation(summary = "查询我的售后履约工单", description = "按车主业务员归属查询道路救援和上门维保工单，并统一返回待接单、服务中和已完成状态。")
    @GetMapping("/work-orders")
    public AjaxResult listWorkOrders(@Valid SalesmanAfterSaleWorkOrderQueryDTO queryDTO) {
        IPage<SalesmanAfterSaleWorkOrderVO> result = salesmanAfterSaleService
            .listWorkOrders(getRequiredDistUserId(), queryDTO);
        return AjaxResult.success(result);
    }

    @Operation(summary = "查询售后履约工单详情", description = "仅返回当前业务员归属车主的道路救援或上门维保工单详情。")
    @GetMapping("/work-orders/{orderType}/{orderId}")
    public AjaxResult getWorkOrder(@PathVariable String orderType, @PathVariable Long orderId) {
        return AjaxResult.success(salesmanAfterSaleService
            .getWorkOrder(getRequiredDistUserId(), orderType, orderId));
    }

    @Operation(summary = "查询我的客户售后案件", description = "仅返回当前业务员推广成交客户的原始售后案件记录，不返回展示文案或履约进度计算结果。")
    @GetMapping("/cases")
    public AjaxResult listCases(SalesmanAfterSaleCaseQueryDTO queryDTO) {
        IPage<SalesmanAfterSaleCaseVO> result = salesmanAfterSaleService.listCases(getRequiredDistUserId(), queryDTO);
        return AjaxResult.success(result);
    }

    @Operation(summary = "查询客户售后案件原始详情", description = "返回案件、跟进事件、购车订单、客户和来源履约工单的白名单原始业务字段；仅限当前业务员自己的成交客户。")
    @GetMapping("/cases/{caseId}")
    public AjaxResult getCaseDetail(@PathVariable Long caseId) {
        return AjaxResult.success(salesmanAfterSaleService.getCaseDetail(getRequiredDistUserId(), caseId));
    }

    @Operation(summary = "新增客户售后跟进记录", description = "仅追加业务员与客户的沟通原始记录，不修改售后案件状态和救援、维保等履约工单状态。")
    @PostMapping("/cases/{caseId}/follow-records")
    public AjaxResult createFollowRecord(@PathVariable Long caseId,
                                          @Valid @RequestBody SalesmanAfterSaleFollowRecordCreateDTO createDTO) {
        return AjaxResult.success(salesmanAfterSaleService.createFollowRecord(getRequiredDistUserId(), caseId, createDTO));
    }

    @Operation(summary = "查询客户待跟进来源原始数据", description = "分别返回金融档案、保险保单和售后案件的原始记录，不计算倒计时、下期还款日或展示优先级。")
    @GetMapping("/reminders")
    public AjaxResult listReminderSources(SalesmanAfterSaleReminderQueryDTO queryDTO) {
        return AjaxResult.success(salesmanAfterSaleService.listReminderSources(getRequiredDistUserId(), queryDTO));
    }
}
