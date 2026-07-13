package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * App 端实名认证资料绑定请求。
 *
 * <p>当前仅接受 18 位二代居民身份证；第 17 位用于推导性别称谓，
 * 因此前端不提交可被伪造的性别字段。</p>
 */
@Data
public class AppUserIdentityBindDTO {

    @NotBlank(message = "请输入姓名")
    @Size(max = 30, message = "姓名长度不能超过30个字符")
    private String realName;

    @NotBlank(message = "请输入身份证号")
    @Pattern(regexp = "^[1-9]\\d{16}[0-9Xx]$", message = "请输入有效的18位身份证号")
    private String idCardNo;
}
