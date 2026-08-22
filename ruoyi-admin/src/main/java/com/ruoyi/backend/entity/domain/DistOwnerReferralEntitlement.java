package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 每个被推荐购车订单对应一条不可回溯改价的权益快照。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_owner_referral_entitlement")
public class DistOwnerReferralEntitlement extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long programId;
    private Long beneficiaryUserId;
    private Long referralRecordId;
    private Long sourceOrderId;
    private Long qualificationOrderId;
    private String rewardMode;
    private String entitlementStatus;
    private Long orderRewardCents;
    private Long deliveryRewardCents;
    private Integer milestoneCounted;
    private LocalDateTime depositPaidTime;
    private LocalDateTime deliveredTime;
    private String idempotencyKey;
    private String ruleSnapshot;
}
