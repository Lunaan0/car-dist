package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 人工标记、解除或再次发送逾期提醒的并发安全请求。 */
@Data
public class RepaymentReminderActionDTO {
    @NotBlank(message = "请求标识不能为空")
    @Size(max = 64, message = "请求标识不能超过64个字符")
    private String requestId;

    @NotBlank(message = "操作原因不能为空")
    @Size(max = 255, message = "操作原因不能超过255个字符")
    private String reason;

    @NotNull(message = "数据版本不能为空")
    private Integer version;
}
