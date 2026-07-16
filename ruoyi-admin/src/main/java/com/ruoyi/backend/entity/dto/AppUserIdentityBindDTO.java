package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * App 端实名认证资料绑定请求。
 *
 * <p>当前仅校验资料必填和姓名长度，暂不校验姓名内容、身份证长度及校验位；
 * 身份证号原样保存，后续恢复实名认证规则时再统一收紧校验。</p>
 */
@Data
public class AppUserIdentityBindDTO {

    @NotBlank(message = "请输入姓名")
    @Size(max = 30, message = "姓名长度不能超过30个字符")
    private String realName;

    @NotBlank(message = "请输入身份证号")
    private String idCardNo;
}
