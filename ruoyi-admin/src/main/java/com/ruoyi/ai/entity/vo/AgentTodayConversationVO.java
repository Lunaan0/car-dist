package com.ruoyi.ai.entity.vo;

import java.util.List;

/** 当前车主在北京时间当天最后活跃的 AI 会话及其已完成消息。 */
public record AgentTodayConversationVO(
    String conversationId,
    List<AgentMessageVO> messages
) {
}
