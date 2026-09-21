package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * App 端实名认证资料绑定请求。
 *
 * <p>服务层会进一步校验姓名字符范围和身份证校验位；请求走 HTTPS，响应只返回脱敏资料，
 * 日志中不得记录完整身份证号。</p>
 */
@Data
public class AppUserIdentityBindDTO {

    @NotBlank(message = "请输入姓名")
    @Size(max = 30, message = "姓名长度不能超过30个字符")
    private String realName;

    @NotBlank(message = "请输入身份证号")
    private String idCardNo;
}
