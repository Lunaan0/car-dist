package com.ruoyi.ai.entity.vo;

import java.util.Date;

/** 当日 AI 会话中的原始消息数据。 */
public record AgentMessageVO(
    Long id,
    String role,
    String content,
    String messageStatus,
    Date createTime
) {
}
