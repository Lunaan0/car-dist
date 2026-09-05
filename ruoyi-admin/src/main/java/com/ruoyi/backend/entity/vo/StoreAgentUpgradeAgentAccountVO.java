package com.ruoyi.backend.entity.vo;

import lombok.Data;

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
}
