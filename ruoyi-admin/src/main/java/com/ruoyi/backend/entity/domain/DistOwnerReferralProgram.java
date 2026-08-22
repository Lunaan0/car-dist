package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 车主在无贷款时选择的转介绍收益方案。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_owner_referral_program")
public class DistOwnerReferralProgram extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long qualificationOrderId;
    private String rewardMode;
    private String programStatus;
    private String ruleVersion;
    private Integer targetCount;
    private Long orderRewardCents;
    private Long deliveryRewardCents;
    private Long freeCarPriceLimitCents;
    private Integer freeCarUsed;
    private Integer freeCarAbandoned;
    private Integer revision;
}
