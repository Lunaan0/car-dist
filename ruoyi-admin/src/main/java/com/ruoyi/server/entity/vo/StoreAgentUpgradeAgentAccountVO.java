package com.ruoyi.server.entity.vo;

import com.ruoyi.server.service.RegionalAgentOrganizationService;
import lombok.Data;

import java.util.List;

/** 预创建代理账号返回值，不包含密码或短信验证码。 */
@Data
public class StoreAgentUpgradeAgentAccountVO {
    private Long applicationId;
    private Long userId;
    private String username;
    private String realName;
    private String phone;
    private String roleType;
    private Integer level;
    private Long companyId;
    private String companyName;
    private Long parentId;
    private String parentName;
    private String parentSource;
    private Boolean parentFallback;
    private Boolean rebindPending;
    /** 业务直属上级；缺级时返回虚拟描述，不对应 dist_user 记录。 */
    private RegionalAgentOrganizationService.ParentNode expectedParent;
    /** 当前实际写入 parent_id 的安全承接账号。 */
    private RegionalAgentOrganizationService.ParentNode actualParent;
    private String parentResolutionState;
    private List<RegionalAgentOrganizationService.ParentNode> organizationChain;
    private String activationStatus;
    private String agentSource;
}
