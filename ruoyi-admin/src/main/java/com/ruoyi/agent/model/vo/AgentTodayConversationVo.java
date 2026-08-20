package com.ruoyi.agent.model.vo;

import java.util.List;

/** 当前车主在北京时间当天最后活跃的 AI 会话及其已完成消息。 */
public record AgentTodayConversationVo(
    String conversationId,
    List<AgentMessageVo> messages
) {
}
