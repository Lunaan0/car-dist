package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台处理 App 反馈参数。 */
@Data
public class AppFeedbackHandleDTO {
    @NotBlank(message = "处理状态不能为空")
    private String status;
    @Size(max = 1000, message = "处理回复不能超过1000个字符")
    private String reply;
}
