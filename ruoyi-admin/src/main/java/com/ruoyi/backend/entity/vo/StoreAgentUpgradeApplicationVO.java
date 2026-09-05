package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台门店升级代理申请台账行；数据来源为区域公司资格申请事实。 */
@Data
public class StoreAgentUpgradeApplicationVO {
    private Long id;
    private String sourceType;
    private Long sourceStoreId;
    private String storeName;
    private Long applicantUserId;
    private String applicantName;
    private String applicantPhone;
    private String targetLevel;
    private String provinceName;
    private String cityName;
    private String districtName;
    private Integer thresholdStoreCount;
    private Integer reservedStoreCount;
    private String ruleVersion;
    private String status;
    private Long targetCompanyId;
    private String targetCompanyName;
    private Long agentUserId;
    private Long upgradeFromAgentUserId;
    private String upgradeFromLevel;
    private Long upgradeFromApplicationId;
    private LocalDateTime upgradedAt;
    private String agentUsername;
    private String agentName;
    private String agentPhone;
    private Long parentUserId;
    private String parentUserName;
    private String activationStatus;
    private String passwordSetupStatus;
    private LocalDateTime submittedAt;
    private LocalDateTime approvedAt;
    private LocalDateTime rejectedAt;
    private LocalDateTime cancelledAt;
    private String decisionReason;
}
