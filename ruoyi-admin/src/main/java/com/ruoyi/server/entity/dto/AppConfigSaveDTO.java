package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** App 关于信息后台维护参数。 */
@Data
public class AppConfigSaveDTO {
    @NotBlank(message = "应用名称不能为空")
    @Size(max = 100, message = "应用名称不能超过100个字符")
    private String appName;
    @Size(max = 1000, message = "应用简介不能超过1000个字符")
    private String appDescription;
    @Size(max = 32, message = "客服电话不能超过32个字符")
    private String customerServicePhone;
    @Size(max = 16, message = "用户协议类型不正确")
    private String userAgreementType;
    @Size(max = 500, message = "用户协议链接不能超过500个字符")
    private String userAgreementUrl;
    @Size(max = 100000, message = "用户协议正文不能超过100000个字符")
    private String userAgreementContent;
    @Size(max = 16, message = "隐私政策类型不正确")
    private String privacyPolicyType;
    @Size(max = 500, message = "隐私政策链接不能超过500个字符")
    private String privacyPolicyUrl;
    @Size(max = 100000, message = "隐私政策正文不能超过100000个字符")
    private String privacyPolicyContent;
}
