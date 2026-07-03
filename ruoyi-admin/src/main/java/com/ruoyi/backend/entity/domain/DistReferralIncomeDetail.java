package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 推广收益明细流水表
 * </p>
 *
 * @author author
 * @since 2026-07-03
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_referral_income_detail")
public class DistReferralIncomeDetail extends BaseEntity {

    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 收益归属用户ID dist_user.id
     */
    private Long userId;

    /**
     * 关联推介记录ID dist_referral_record.id
     */
    private Long referralRecordId;

    /**
     * 关联订单ID car_order.id
     */
    private Long orderId;

    /**
     * 关联门店ID dist_store.id
     */
    private Long storeId;

    /**
     * 收益类型 car_order_bonus/car_delivery_bonus/store_sign_bonus/manager_bonus/milestone_bonus/reverse
     */
    private String incomeType;

    /**
     * 业务类型 referral/manager/milestone/reverse
     */
    private String businessType;

    /**
     * 幂等业务号，同一业务只允许入账一次
     */
    private String businessNo;

    /**
     * 金额，单位分；冲正可记负数
     */
    private Long amountCents;

    /**
     * 状态 pending/available/settled/reversed/cancelled
     */
    private String incomeStatus;

    /**
     * 应到账时间
     */
    private LocalDateTime availableTime;

    /**
     * 实际到账/结算时间
     */
    private LocalDateTime settledTime;

    /**
     * 冲正时间
     */
    private LocalDateTime reversedTime;

    /**
     * 事件来源用户ID，例如被推荐客户/下级成员
     */
    private Long sourceUserId;

    /**
     * 事件来源角色 owner/distributor/marketing_mgr/store
     */
    private String sourceRole;

    /**
     * 奖励规则快照，避免后续规则调整影响历史数据
     */
    private String ruleSnapshot;



}
