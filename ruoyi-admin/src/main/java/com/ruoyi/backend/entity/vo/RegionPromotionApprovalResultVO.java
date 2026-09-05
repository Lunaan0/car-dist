package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 门店升级代理审批结果；只返回账号识别信息，不返回密码或短信验证码。 */
@Data
public class RegionPromotionApprovalResultVO {
    private Long applicationId;
    private Long agentUserId;
    private String agentUsername;
    private String agentName;
    private String agentPhone;
    private Long companyId;
    private String companyName;
    private Long parentUserId;
    private String parentUserName;
    private String parentSource;
    private Boolean parentFallback;
    private Boolean rebindPending;
    private String activationStatus;
    private String passwordSetupStatus;
}
