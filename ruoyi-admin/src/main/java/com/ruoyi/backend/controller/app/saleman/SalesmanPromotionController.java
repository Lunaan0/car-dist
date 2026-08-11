package com.ruoyi.backend.controller.app.saleman;

import com.ruoyi.backend.entity.vo.AppPromotionOverviewVO;
import com.ruoyi.backend.entity.dto.SalesmanPromotionLedgerQueryDTO;
import com.ruoyi.backend.service.SalesmanPromotionLedgerService;
import com.ruoyi.backend.service.AppPromotionService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 业务员端推广码、渠道入口和转化统计接口。 */
@Tag(name = "SalesmanPromotion", description = "业务员端推广码与渠道归因接口")
@RestController
@RequestMapping("/app/salesman/promotion")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class SalesmanPromotionController {

    private final AppPromotionService appPromotionService;
    private final SalesmanPromotionLedgerService salesmanPromotionLedgerService;

    @Operation(summary = "查询当前业务员的推广码与渠道数据", description = "从当前 App 登录令牌确定业务员，不接收或信任前端传入的用户 ID。")
    @GetMapping("/overview")
    public AjaxResult overview(@RequestParam(defaultValue = "1") Integer days) {
        AppPromotionOverviewVO result = appPromotionService.getOverview(getRequiredDistUserId(), days);
        return AjaxResult.success(result);
    }

    @Operation(summary = "查询我的拓客成交台账", description = "仅返回当前登录业务员既负责线索且为订单推广人的已成交新车订单，金额单位为分。")
    @GetMapping("/ledger")
    public AjaxResult ledger(SalesmanPromotionLedgerQueryDTO queryDTO) {
        return AjaxResult.success(salesmanPromotionLedgerService.page(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "按订单查询拓客成交详情", description = "返回当前业务员本人订单归因、客户信息和完整跟进日志。")
    @GetMapping("/ledger/orders/{orderId}")
    public AjaxResult ledgerOrderDetail(@PathVariable Long orderId) {
        return AjaxResult.success(salesmanPromotionLedgerService.detail(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "兼容按线索查询拓客成交详情", description = "旧客户端按线索编号查询时返回该线索最近一笔成交订单。")
    @GetMapping("/ledger/{leadId}")
    public AjaxResult ledgerDetail(@PathVariable Long leadId) {
        return AjaxResult.success(salesmanPromotionLedgerService.detailByLeadId(getRequiredDistUserId(), leadId));
    }

    @Operation(summary = "记录推广入口访问")
    @PostMapping("/visit")
    public AjaxResult visit(@RequestBody Map<String, String> body) {
        appPromotionService.recordVisit(body.get("token"), getRequiredDistUserId());
        return AjaxResult.success();
    }
}
