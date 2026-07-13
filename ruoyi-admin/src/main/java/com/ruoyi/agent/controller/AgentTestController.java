package com.ruoyi.agent.controller;

import com.ruoyi.agent.service.IAgentChatService;
import com.ruoyi.common.core.domain.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 智能助手基础连通性测试接口。 */
@Tag(name = "智能助手", description = "智能助手基础对话接口")
@RestController
@RequestMapping("/agent/chat")
public class AgentTestController {

    private final IAgentChatService agentChatService;

    public AgentTestController(IAgentChatService agentChatService) {
        this.agentChatService = agentChatService;
    }

    @Operation(summary = "测试智能助手对话", description = "向当前配置的 DeepSeek 对话模型发送测试消息，并返回模型原始文本结果")
    @GetMapping("/test")
    public Result<String> chat(
        @Parameter(description = "发送给模型的测试消息", example = "你好，请介绍一下你自己")
        @RequestParam(defaultValue = "你好，请介绍一下你自己") String message) {
        return Result.success(agentChatService.chat(message));
    }
}
