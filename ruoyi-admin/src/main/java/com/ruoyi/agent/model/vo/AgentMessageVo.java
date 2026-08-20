package com.ruoyi.agent.model.vo;

import java.util.Date;

/** 当日 AI 会话中的原始消息数据。 */
public record AgentMessageVo(
    Long id,
    String role,
    String content,
    String messageStatus,
    Date createTime
) {
}
