package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.service.TechnicianOrderService;
import com.ruoyi.backend.entity.dto.TechnicianOrderCompleteDTO;
import com.ruoyi.backend.entity.dto.TechnicianOrderQueryDTO;
import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;

/** 技师对后台指派订单作出接单确认，不能绕过审核状态直接接单。 */
@Tag(name = "AppTechnicianOrder", description = "App 技师接单接口")
@RestController
@RequestMapping("/app/technician/orders")
@RequiredArgsConstructor
public class AppTechnicianOrderController {
    private final TechnicianOrderService technicianOrderService;

    @Operation(summary = "查询可接订单", description = "返回当前已审核、已开启接单且具备服务所需技能的其他用户未承接订单；维保和救援订单会按等待时长逐步放开评分门槛，未达到当前门槛的技师不会看到订单。本人下单或下单账号缺失的订单不会开放自主接单。已认证但暂停接单时正常返回空分页，不报错；配件配送和到店安装不受评分阶梯限制。")
    @GetMapping("/available")
    public AjaxResult available(TechnicianOrderQueryDTO query) {
        return AjaxResult.success(technicianOrderService.listAvailable(getRequiredDistUserId(), query));
    }

    @Operation(summary = "查询我的处理中订单", description = "返回当前技师已承接但尚未完成或取消的救援、维保和配件订单；维保和救援被平台派单后保持状态 0，技师需要先确认接单，再开始对应服务。")
    @GetMapping("/active")
    public AjaxResult active(TechnicianOrderQueryDTO query) {
        return AjaxResult.success(technicianOrderService.listActive(getRequiredDistUserId(), query));
    }

    @Operation(summary = "承接订单", description = "服务端会在提交瞬间重新校验维保或救援订单的评分开放门槛，再用条件更新锁定未承接订单；承接成功后订单立即不再出现在其他技师的可接订单列表。")
    @PostMapping("/{orderType}/{orderId}/claim")
    public AjaxResult claim(@PathVariable String orderType, @PathVariable Long orderId) {
        technicianOrderService.claim(getRequiredDistUserId(), orderType, orderId);
        return AjaxResult.success();
    }

    @Operation(summary = "查询已完成订单", description = "返回当前技师实际承接且已经完成的道路救援、上门维保和配件订单。")
    @GetMapping("/completed")
    public AjaxResult completed(TechnicianOrderQueryDTO query) {
        return AjaxResult.success(technicianOrderService.listCompleted(getRequiredDistUserId(), query));
    }

    @Operation(summary = "确认接单", description = "仅审核通过且被明确指派的技师可确认对应维保或道路救援订单。")
    @PostMapping("/{orderType}/{orderId}/accept")
    public AjaxResult accept(@PathVariable String orderType, @PathVariable Long orderId) {
        technicianOrderService.accept(getRequiredDistUserId(), orderType, orderId);
        return AjaxResult.success();
    }

    @Operation(summary = "开始服务", description = "状态 1 的维保订单由技师确认开始服务，状态 1 的救援订单由技师确认到达现场，成功后统一进入状态 2。")
    @PostMapping("/{orderType}/{orderId}/start")
    public AjaxResult start(@PathVariable String orderType, @PathVariable Long orderId) {
        technicianOrderService.start(getRequiredDistUserId(), orderType, orderId);
        return AjaxResult.success();
    }

    @Operation(summary = "完成服务订单", description = "维保、救援和配件订单均只能由承接技师在状态 2 的实际履约阶段确认完成；完工图片和备注均为可选资料。")
    @PostMapping("/{orderType}/{orderId}/complete")
    public AjaxResult complete(@PathVariable String orderType, @PathVariable Long orderId,
                               @Valid @RequestBody(required = false) TechnicianOrderCompleteDTO completion) {
        technicianOrderService.complete(getRequiredDistUserId(), orderType, orderId, completion);
        return AjaxResult.success();
    }
}
