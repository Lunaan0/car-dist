package com.ruoyi.backend.controller.app;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.ChargingStationPageDTO;
import com.ruoyi.backend.entity.dto.ChargingOrderCreateDTO;
import com.ruoyi.backend.entity.dto.ChargingOrderReviewDTO;
import com.ruoyi.backend.entity.vo.AppChargingOrderCreateVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderDetailVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderHistoryVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderFinishVO;
import com.ruoyi.backend.entity.vo.ChargingAllStatsVo;
import com.ruoyi.backend.entity.vo.ChargingConfirmVo;
import com.ruoyi.backend.entity.vo.ChargingStationDetailVo;
import com.ruoyi.backend.entity.vo.ChargingStationVo;
import com.ruoyi.backend.service.IDistChargingOrderService;
import com.ruoyi.backend.service.IDistChargingPileService;
import com.ruoyi.backend.service.IDistChargingStationService;
import static com.ruoyi.backend.utils.AppSecurityUtils.resolveDistUserId;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.utils.ip.IpUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.validation.annotation.Validated;

/**
 * App 充电站接口。
 *
 * <p>管理端已经有充电站统计、列表和详情能力，这里只做 App 协议层封装，
 * 复用现有业务 service，避免前端直接依赖管理端路径。</p>
 */
@Tag(name = "AppChargingStation", description = "App 充电站接口")
@RestController
@RequestMapping("/app/charging")
@RequiredArgsConstructor
public class AppChargingStationController {

    private final IDistChargingStationService chargingStationService;
    private final IDistChargingPileService chargingPileService;
    private final IDistChargingOrderService chargingOrderService;

    @Operation(summary = "查询充电站统计", description = "返回 App 充电站首页顶部展示的覆盖城市、充电桩数量和全天服务信息。")
    @GetMapping("/stats")
    public AjaxResult stats() {
        ChargingAllStatsVo data = chargingStationService.allInfo();
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询充电站列表", description = "按城市和关键词查询启用中的充电站，城市通常来自高德 IP 定位结果。")
    @GetMapping("/list")
    public AjaxResult list(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false, defaultValue = "1") Integer pageNum,
            @RequestParam(required = false, defaultValue = "10") Integer pageSize,
            HttpServletRequest request) {
        ChargingStationPageDTO pageDTO = new ChargingStationPageDTO();
        pageDTO.setCity(city);
        pageDTO.setStationName(keyword);
        pageDTO.setPageNum(pageNum);
        pageDTO.setPageSize(pageSize);
        pageDTO.setClientIp(IpUtils.getPublicIpAddr(request));
        IPage<ChargingStationVo> data = chargingStationService.listPage(pageDTO);
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询充电站详情", description = "返回 App 充电站详情页需要的站点、费用、充电桩和实时状态信息。")
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id) {
        ChargingStationDetailVo data = chargingStationService.getStationDetail(id);
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询充电下单确认信息", description = "返回所选充电桩的可用状态、所属站点、实时电参和每度综合单价，供 App 在创建订单前展示和校验。")
    @GetMapping("/piles/{pileId}/confirm")
    public AjaxResult confirmInfo(@PathVariable Long pileId) {
        ChargingConfirmVo data = chargingPileService.getConfirmInfo(pileId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询历史充电订单", description = "返回当前 App 用户的历史充电订单列表。")
    @GetMapping("/orders/history")
    public AjaxResult historyOrders(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false, defaultValue = "1") Integer pageNum,
            @RequestParam(required = false, defaultValue = "10") Integer pageSize) {
        Long distUserId = resolveDistUserId(userId);
        IPage<AppChargingOrderHistoryVO> data = chargingOrderService.listAppHistory(distUserId, pageNum, pageSize);
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询充电订单详情", description = "返回当前 App 用户指定充电订单的结算、站点、充电桩和实时快照信息。")
    @GetMapping("/orders/{orderId}")
    public AjaxResult orderDetail(
            @PathVariable Long orderId,
            @RequestParam(required = false) Long userId) {
        Long distUserId = resolveDistUserId(userId);
        AppChargingOrderDetailVO data = chargingOrderService.getAppDetail(distUserId, orderId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "创建并启动充电订单", description = "同一用户已有充电中订单时返回原订单，存在已完成但未支付订单时返回该账单并要求先支付；仅在没有阻断订单且充电桩可用时创建新订单。")
    @PostMapping("/orders")
    public AjaxResult createOrder(@Validated @RequestBody ChargingOrderCreateDTO dto,
                                  @RequestParam(required = false) Long userId) {
        AppChargingOrderCreateVO data = chargingOrderService.createAppOrder(resolveDistUserId(userId), dto);
        return AjaxResult.success(data);
    }

    @Operation(summary = "结束充电订单", description = "仅订单所属用户可发起结束充电；平台向在线充电桩下发远程停止指令，收到设备终态报文后自动结算并释放充电桩。")
    @PostMapping("/orders/{orderId}/finish")
    public AjaxResult finishOrder(@PathVariable Long orderId,
                                  @RequestParam(required = false) Long userId) {
        AppChargingOrderFinishVO data = chargingOrderService.finishAppOrder(resolveDistUserId(userId), orderId);
        return AjaxResult.success(data);
    }

    @Operation(summary = "提交充电订单评价", description = "仅订单所属用户可对已完成的充电订单提交一次 1 至 5 分评价。")
    @PostMapping("/orders/{orderId}/review")
    public AjaxResult reviewOrder(@PathVariable Long orderId,
                                  @Validated @RequestBody ChargingOrderReviewDTO dto,
                                  @RequestParam(required = false) Long userId) {
        chargingOrderService.reviewAppOrder(resolveDistUserId(userId), orderId, dto);
        return AjaxResult.success();
    }
}
