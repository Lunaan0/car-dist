package com.ruoyi.backend.controller.app;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.ChargingStationPageDTO;
import com.ruoyi.backend.entity.vo.AppChargingOrderDetailVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderHistoryVO;
import com.ruoyi.backend.entity.vo.ChargingAllStatsVo;
import com.ruoyi.backend.entity.vo.ChargingStationDetailVo;
import com.ruoyi.backend.entity.vo.ChargingStationVo;
import com.ruoyi.backend.service.IDistChargingOrderService;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.backend.utils.AppControllerSupport;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.utils.StringUtils;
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
public class AppChargingStationController extends AppControllerSupport {

    private final IDistChargingStationService chargingStationService;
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
        pageDTO.setClientIp(resolveLookupIp(request));
        IPage<ChargingStationVo> data = chargingStationService.listPage(pageDTO);
        return AjaxResult.success(data);
    }

    /**
     * 解析高德 IP 定位使用的客户端 IP。
     *
     * <p>App 端列表不额外要求传经纬度，后端会从请求头和 remoteAddr 解析当前客户端 IP。开发环境、
     * 内网代理或本机调试时经常只能拿到 127.0.0.1、192.168.x.x 等内网地址，高德无法用这类 IP
     * 定位，因此这里返回 null，让高德按服务端出口公网 IP 尝试定位，避免把无效内网 IP 传给高德。</p>
     */
    private String resolveLookupIp(HttpServletRequest request) {
        String lookupIp = IpUtils.getIpAddr(request);
        if (StringUtils.isBlank(lookupIp) || IpUtils.isUnknown(lookupIp) || IpUtils.internalIp(lookupIp)) {
            return null;
        }
        return lookupIp;
    }

    @Operation(summary = "查询充电站详情", description = "返回 App 充电站详情页需要的站点、费用、充电桩和实时状态信息。")
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id) {
        ChargingStationDetailVo data = chargingStationService.getStationDetail(id);
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询历史充电订单", description = "返回当前 App 用户的历史充电订单列表。")
    @GetMapping("/orders/history")
    public AjaxResult historyOrders(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false, defaultValue = "1") Integer pageNum,
            @RequestParam(required = false, defaultValue = "10") Integer pageSize) {
        Long distUserId = resolveUserId(userId);
        IPage<AppChargingOrderHistoryVO> data = chargingOrderService.listAppHistory(distUserId, pageNum, pageSize);
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询充电订单详情", description = "返回当前 App 用户指定充电订单的结算、站点、充电桩和实时快照信息。")
    @GetMapping("/orders/{orderId}")
    public AjaxResult orderDetail(
            @PathVariable Long orderId,
            @RequestParam(required = false) Long userId) {
        Long distUserId = resolveUserId(userId);
        AppChargingOrderDetailVO data = chargingOrderService.getAppDetail(distUserId, orderId);
        return AjaxResult.success(data);
    }
}
