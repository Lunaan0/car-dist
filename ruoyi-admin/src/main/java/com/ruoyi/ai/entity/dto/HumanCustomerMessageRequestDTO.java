package com.ruoyi.ai.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** REST 补偿发送消息时使用的请求结构，WebSocket 使用同名字段的 JSON 协议。 */
public record HumanCustomerMessageRequestDTO(
    @NotBlank(message = "请输入消息内容")
    @Size(max = 2000, message = "消息内容不能超过 2000 个字符")
    String content,
    @Size(max = 64, message = "客户端消息标识不能超过 64 个字符")
    String clientMessageId
) {
}
