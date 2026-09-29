package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/** 后台门店升级代理申请台账行；数据来源为区域公司资格申请事实。 */
@Data
public class StoreAgentUpgradeApplicationVO {
    private Long id;
    private String sourceType;
    private Long sourceStoreId;
    private String storeName;
    private Long applicantUserId;
    private String applicantName;
    private String applicantUsername;
    private String applicantPhone;
    private String targetLevel;
    private String provinceName;
    private String cityName;
    private String districtName;
    private Integer thresholdStoreCount;
    private Integer reservedStoreCount;
    /** 当前仍可用于资格兑换的有效推荐门店数。 */
    private Integer currentEligibleStoreCount;
    /** 已被本申请消费的推荐门店数；审核通过后使用该字段，不再误读 reservedStoreCount。 */
    private Integer consumedStoreCount;
    /** 驳回、撤回或失效后释放的门店名额。 */
    private Integer releasedStoreCount;
    /** 面向页面的状态化进度文案。 */
    private String progressText;
    /** 申请提交时的三级门槛可读快照，同时保留原始 ruleVersion。 */
    private Map<String, Object> ruleSnapshot;
    /** 预占、消费、释放和当前可用数量的结构化进度。 */
    private Map<String, Object> progress;
    private String ruleVersion;
    private String status;
    private Long targetCompanyId;
    private String targetCompanyName;
    private String targetCompanyType;
    private String expectedCompanyType;
    /** valid/pending_auto_repair/manual_review。 */
    private String bindingStatus;
    private String bindingMessage;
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
