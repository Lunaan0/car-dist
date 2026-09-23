package com.ruoyi.server.entity.vo;

import com.ruoyi.server.service.RegionalAgentOrganizationService;
import lombok.Data;

import java.util.List;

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
    /** 业务直属上级；可能是没有真实账号的只读占位节点。 */
    private RegionalAgentOrganizationService.ParentNode expectedParent;
    /** 当前实际写入 parent_id 的承接账号。 */
    private RegionalAgentOrganizationService.ParentNode actualParent;
    private String parentResolutionState;
    private List<RegionalAgentOrganizationService.ParentNode> organizationChain;
    private String activationStatus;
    private String passwordSetupStatus;
    private Long applicationVersion;
}
