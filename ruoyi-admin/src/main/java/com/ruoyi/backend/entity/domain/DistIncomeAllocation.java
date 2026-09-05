package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 订单收益归属底表。
 *
 * <p>区域代理的逐单记录只保存在本表且仅财务可见，不直接进入可提现台账；业务员、门店和主管
 * 也先在本表冻结默认金额，待财务结算后才写入现金台账。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_income_allocation")
public class DistIncomeAllocation extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String idempotencyKey;
    private Long orderId;
    private String orderNo;
    /** 业务来源类型，配件/充电/维保/救援等非购车订单使用。 */
    private String sourceType;
    private Long beneficiaryUserId;
    private String beneficiaryName;
    private Long storeId;
    private String roleLevel;
    private String benefitType;
    private Long defaultAmountCents;
    private Long adjustedAmountCents;
    private String allocationStatus;
    private String visibilityScope;
    private String settlementMode;
    private LocalDateTime eligibleTime;
    private Long batchId;
    private Long batchItemId;
    private Long ledgerId;
    /** 归属收益对应的利润项，便于从利润确认追溯到分佣明细。 */
    private Long profitItemId;
    private String ruleVersion;
    private String attributionSnapshotJson;
    private String adjustmentReason;
    private String adjustedBy;
    private LocalDateTime adjustedTime;
}
