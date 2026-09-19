package com.ruoyi.ai.entity.dto;

import jakarta.validation.constraints.Size;

/** 车主主动转人工或直接发起人工咨询的请求。 */
public record HumanCustomerSessionCreateRequestDTO(
    String aiConversationId,
    @Size(max = 2000, message = "咨询内容不能超过 2000 个字符")
    String content,
    String source,
    @Size(max = 100, message = "消息幂等标识不能超过 100 个字符")
    String clientMessageId
) {
}
