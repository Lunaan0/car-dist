package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 小程序微信广告组件运行状态上报参数。 */
@Data
public class AppWechatAdRuntimeReportDTO {

    /** LOAD 表示组件加载成功，ERROR 表示微信组件无法展示广告。 */
    @NotBlank(message = "广告运行状态不能为空")
    @Pattern(regexp = "LOAD|ERROR", message = "广告运行状态仅支持LOAD或ERROR")
    private String runtimeStatus;

    /** 微信组件 error 回调中的错误码；加载成功时不传。 */
    @Size(max = 64, message = "广告错误码长度不能超过64个字符")
    private String errorCode;

    /** 微信组件 error 回调中的错误信息；严禁上传用户输入或个人信息。 */
    @Size(max = 255, message = "广告错误信息长度不能超过255个字符")
    private String errorMessage;
}
