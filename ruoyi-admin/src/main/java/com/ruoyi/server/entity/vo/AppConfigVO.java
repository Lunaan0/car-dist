package com.ruoyi.server.entity.vo;

import lombok.Builder;
import lombok.Data;

/** App 对外公开的关于信息白名单，不暴露后台审计字段。 */
@Data
@Builder
public class AppConfigVO {
    private String appName;
    private String appDescription;
    private String customerServicePhone;
    private String userAgreementType;
    private String userAgreementUrl;
    private String userAgreementContent;
    private String privacyPolicyType;
    private String privacyPolicyUrl;
    private String privacyPolicyContent;
}
