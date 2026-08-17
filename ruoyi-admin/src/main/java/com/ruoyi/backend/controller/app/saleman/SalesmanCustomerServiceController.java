package com.ruoyi.backend.controller.app.saleman;

import com.ruoyi.agent.model.dto.HumanCustomerMessageRequest;
import com.ruoyi.agent.service.IHumanCustomerService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 业务员在客户管理中接待车主人工咨询的接口。 */
@Tag(name = "业务员人工客服", description = "业务员查询、接入和回复车主人工客服会话")
@RestController
@RequestMapping("/app/salesman/customer-service")
public class SalesmanCustomerServiceController {

    private final IHumanCustomerService humanCustomerService;

    public SalesmanCustomerServiceController(IHumanCustomerService humanCustomerService) {
        this.humanCustomerService = humanCustomerService;
    }

    @Operation(summary = "查询人工客服会话列表", description = "返回分配给当前业务员及公共待接入池中的会话")
    @GetMapping("/sessions")
    public AjaxResult list(@RequestParam(required = false) String status) {
        return AjaxResult.success(humanCustomerService.listForSalesman(getRequiredDistUserId(), status));
    }

    @Operation(summary = "查询人工客服待办统计", description = "返回当前业务员的未读车主消息数和待接入客户数")
    @GetMapping("/unread-count")
    public AjaxResult unreadCount() {
        return AjaxResult.success(humanCustomerService.unreadCountForSalesman(getRequiredDistUserId()));
    }

    @Operation(summary = "查询人工客服会话详情", description = "仅允许当前业务员查询本人会话或公共待接入会话")
    @GetMapping("/sessions/{sessionId}")
    public AjaxResult detail(@PathVariable String sessionId) {
        return AjaxResult.success(humanCustomerService.getForSalesman(getRequiredDistUserId(), sessionId));
    }

    @Operation(summary = "查询人工客服消息", description = "可传入最后一条消息 ID 增量同步断线期间的新消息")
    @GetMapping("/sessions/{sessionId}/messages")
    public AjaxResult messages(@PathVariable String sessionId, @RequestParam(required = false) Long afterMessageId) {
        return AjaxResult.success(humanCustomerService.listMessagesForSalesman(getRequiredDistUserId(), sessionId, afterMessageId));
    }

    @Operation(summary = "标记人工客服消息已读", description = "将当前业务员打开详情时已有的人工客服消息标记为已读")
    @PostMapping("/sessions/{sessionId}/read")
    public AjaxResult markRead(@PathVariable String sessionId) {
        return AjaxResult.success(humanCustomerService.markSalesmanMessagesRead(getRequiredDistUserId(), sessionId));
    }

    @Operation(summary = "查询转接前 AI 对话", description = "返回当前业务员有权处理的人工会话所关联的已完成 AI 对话消息")
    @GetMapping("/sessions/{sessionId}/ai-history")
    public AjaxResult aiHistory(@PathVariable String sessionId) {
        return AjaxResult.success(humanCustomerService.listAiHistoryForSalesman(getRequiredDistUserId(), sessionId));
    }

    @Operation(summary = "接入人工客服会话", description = "业务员接入公共待接入会话或确认本人已分配会话")
    @PostMapping("/sessions/{sessionId}/accept")
    public AjaxResult accept(@PathVariable String sessionId) {
        return AjaxResult.success(humanCustomerService.accept(getRequiredDistUserId(), sessionId));
    }

    @Operation(summary = "发送人工客服消息", description = "业务员向已接入的车主人工客服会话发送文本消息")
    @PostMapping("/sessions/{sessionId}/messages")
    public AjaxResult send(@PathVariable String sessionId, @Valid @RequestBody HumanCustomerMessageRequest request) {
        return AjaxResult.success(humanCustomerService.sendSalesmanMessage(getRequiredDistUserId(), sessionId,
            request.content(), request.clientMessageId()));
    }

    @Operation(summary = "结束人工客服会话", description = "业务员结束本人正在处理的人工客服会话")
    @PostMapping("/sessions/{sessionId}/close")
    public AjaxResult close(@PathVariable String sessionId) {
        return AjaxResult.success(humanCustomerService.closeForSalesman(getRequiredDistUserId(), sessionId));
    }

    @Operation(summary = "获取人工客服实时连接票据", description = "返回业务员建立 WebSocket 连接使用的一次性短期票据")
    @PostMapping("/ws-ticket")
    public AjaxResult wsTicket() {
        return AjaxResult.success(humanCustomerService.createWsTicket(getRequiredDistUserId(), "salesman"));
    }
}
