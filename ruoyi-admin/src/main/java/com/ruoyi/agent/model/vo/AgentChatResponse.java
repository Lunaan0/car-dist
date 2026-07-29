package com.ruoyi.agent.model.vo;

/** 小程序一次完整对话请求的原始回复数据。 */
public record AgentChatResponse(String conversationId, String content) {
}
