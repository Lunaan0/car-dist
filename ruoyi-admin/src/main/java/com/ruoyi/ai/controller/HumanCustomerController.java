package com.ruoyi.ai.controller;

import com.ruoyi.ai.entity.dto.HumanCustomerMessageRequestDTO;
import com.ruoyi.ai.entity.dto.HumanCustomerSessionCreateRequestDTO;
import com.ruoyi.ai.service.IHumanCustomerService;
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

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/** 车主侧人工客服接口。 */
@Tag(name = "人工客服", description = "车主转接人工客服、查询会话和发送消息")
@RestController
@RequestMapping("/app/agent/human")
public class HumanCustomerController {

    private final IHumanCustomerService humanCustomerService;

    public HumanCustomerController(IHumanCustomerService humanCustomerService) {
        this.humanCustomerService = humanCustomerService;
    }

    @Operation(summary = "创建人工客服会话", description = "AI 无法回答或车主主动咨询时创建或复用当前有效人工会话")
    @PostMapping("/sessions")
    public AjaxResult create(@Valid @RequestBody HumanCustomerSessionCreateRequestDTO request) {
        return AjaxResult.success(humanCustomerService.createOrReuseForOwner(getRequiredDistUserId(),
            request.aiConversationId(), request.content(), request.clientMessageId()));
    }

    @Operation(summary = "查询当前人工会话", description = "返回车主当前等待、已分配或沟通中的人工客服会话，不存在时返回空数据")
    @GetMapping("/sessions/current")
    public AjaxResult current() {
        return AjaxResult.success(humanCustomerService.getCurrentForOwner(getRequiredDistUserId()));
    }

    @Operation(summary = "查询人工客服未读消息数", description = "统计当前车主有效人工会话中尚未读取的业务员消息总数")
    @GetMapping("/unread-count")
    public AjaxResult unreadCount() {
        return AjaxResult.success(humanCustomerService.unreadCountForOwner(getRequiredDistUserId()));
    }

    @Operation(summary = "查询人工会话详情", description = "仅允许车主查询自己的人工客服会话")
    @GetMapping("/sessions/{sessionId}")
    public AjaxResult detail(@PathVariable String sessionId) {
        return AjaxResult.success(humanCustomerService.getForOwner(getRequiredDistUserId(), sessionId));
    }

    @Operation(summary = "查询人工客服消息", description = "可传入最后一条消息 ID 增量同步断线期间的新消息")
    @GetMapping("/sessions/{sessionId}/messages")
    public AjaxResult messages(@PathVariable String sessionId, @RequestParam(required = false) Long afterMessageId) {
        return AjaxResult.success(humanCustomerService.listMessagesForOwner(getRequiredDistUserId(), sessionId, afterMessageId));
    }

    @Operation(summary = "标记人工客服消息已读", description = "进入具体人工会话后记录当前车主已经看到的最新业务员消息")
    @PostMapping("/sessions/{sessionId}/read")
    public AjaxResult markRead(@PathVariable String sessionId) {
        return AjaxResult.success(humanCustomerService.markOwnerMessagesRead(getRequiredDistUserId(), sessionId));
    }

    @Operation(summary = "查询转接前 AI 对话", description = "返回当前车主人工客服会话所关联的已完成 AI 对话消息")
    @GetMapping("/sessions/{sessionId}/ai-history")
    public AjaxResult aiHistory(@PathVariable String sessionId) {
        return AjaxResult.success(humanCustomerService.listAiHistoryForOwner(getRequiredDistUserId(), sessionId));
    }

    @Operation(summary = "补偿发送人工客服消息", description = "用于 WebSocket 断线时保证车主消息可持久化")
    @PostMapping("/sessions/{sessionId}/messages")
    public AjaxResult send(@PathVariable String sessionId, @Valid @RequestBody HumanCustomerMessageRequestDTO request) {
        return AjaxResult.success(humanCustomerService.sendOwnerMessage(getRequiredDistUserId(), sessionId,
            request.content(), request.clientMessageId()));
    }

    @Operation(summary = "结束人工客服会话", description = "车主主动结束当前人工客服会话")
    @PostMapping("/sessions/{sessionId}/close")
    public AjaxResult close(@PathVariable String sessionId) {
        return AjaxResult.success(humanCustomerService.closeForOwner(getRequiredDistUserId(), sessionId));
    }

    @Operation(summary = "获取人工客服实时连接票据", description = "返回一次性短期 WebSocket 握手票据")
    @PostMapping("/ws-ticket")
    public AjaxResult wsTicket() {
        return AjaxResult.success(humanCustomerService.createWsTicket(getRequiredDistUserId(), "owner"));
    }
}
