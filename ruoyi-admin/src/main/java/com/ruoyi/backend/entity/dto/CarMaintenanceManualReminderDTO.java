package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台人工提醒参数，请求ID用于阻止重复点击产生两条消息。 */
@Data
public class CarMaintenanceManualReminderDTO {
    @NotBlank(message = "请求ID不能为空")
    @Pattern(regexp = "[A-Za-z0-9_-]{8,64}", message = "请求ID格式不合法")
    private String requestId;
    @NotBlank(message = "提醒原因不能为空")
    @Size(max = 500, message = "提醒原因不能超过500个字符")
    private String reason;
}
