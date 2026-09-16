package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 门店使用直推有效门店兑换区域分公司资格的申请事实。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_region_promotion_application")
public class DistRegionPromotionApplication extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long sourceStoreId;
    private Long applicantUserId;
    private String targetLevel;
    private String provinceName;
    private String cityName;
    private String districtName;
    private Integer thresholdStoreCount;
    private String ruleVersion;
    private Integer reservedStoreCount;
    private String status;
    /** pending/approved 时为 sourceStoreId:level，其他状态为空，用唯一索引防并发重复申请。 */
    private String activeKey;
    private Long targetCompanyId;
    private Long agentUserId;
    /** 资格开通生命周期：approved_pending_sign/signing/signed_pending_password/effective/sign_failed。 */
    private String qualificationStatus;
    /** 经营协议状态快照：pending_sign/signing/signed/cancelled。 */
    private String contractStatus;
    /** 由本申请生成的区域经营协议。 */
    private Long contractRecordId;
    private LocalDateTime contractSignedAt;
    private LocalDateTime passwordSetupAt;
    private LocalDateTime accountActivatedAt;
    private String contractFailureReason;
    /** 升级申请沿用的原代理账号及其历史申请。 */
    private Long upgradeFromAgentUserId;
    private String upgradeFromLevel;
    private Long upgradeFromApplicationId;
    private LocalDateTime upgradedAt;
    private LocalDateTime submittedAt;
    private LocalDateTime approvedAt;
    private LocalDateTime rejectedAt;
    private LocalDateTime cancelledAt;
    private String decisionReason;
}
