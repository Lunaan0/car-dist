package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 推广收益汇总表
 * </p>
 *
 * @author author
 * @since 2026-07-03
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_referral_reward")
public class DistReferralReward implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 推广人ID(dist_user.id)
     */
    @TableId(value = "user_id", type = IdType.AUTO)
    private Long userId;

    /**
     * 已推介成交总台数
     */
    private Integer totalReferred;

    /**
     * 推车总数（含未完成）
     */
    private Integer carReferralCnt;

    /**
     * 已提车完成台数
     */
    private Integer carDeliveredCnt;

    /**
     * 里程碑目标台数
     */
    private Integer milestoneTarget;

    /**
     * 是否达成10台里程碑
     */
    private Integer isMilestoneReached;

    /**
     * 里程碑奖励是否已领取
     */
    private Integer milestoneClaimed;

    /**
     * 单次推车总奖励(默认5000元)
     */
    private Long singleTotalCents;

    /**
     * 下单时到账(默认2000元)
     */
    private Long orderPayCents;

    /**
     * 提车后补发(默认3000元)
     */
    private Long deliverySupplement;

    /**
     * 下单到账延迟小时数(默认24h)
     */
    private Integer orderPayDelayHrs;

    /**
     * 提车补发延迟天数(默认3天)
     */
    private Integer deliveryDelayDays;

    /**
     * 推荐门店奖金(默认10000元)
     */
    private Long storeReferralBonus;

    /**
     * 已成功推荐门店数量
     */
    private Integer storeReferredCnt;

    /**
     * 直属团队人数
     */
    private Integer directTeamCnt;

    /**
     * 全部团队人数
     */
    private Integer allTeamCnt;

    /**
     * 里程碑类型(clear_loan/free_car/cash_only)
     */
    private String milestoneType;

    /**
     * 可结清贷款车辆价格上限(分,默认20万)
     */
    private Long carPriceLimit;

    /**
     * 里程碑是否仅一次机会(1=是)
     */
    private Integer milestoneUsedOnce;

    /**
     * 达成里程碑后的后续模式(cash_only/continue)
     */
    private String postMilestoneMode;

    /**
     * 周期开始日期(三年制)
     */
    private LocalDate cycleStartDate;

    /**
     * 周期到期日期
     */
    private LocalDate cycleExpireDate;

    /**
     * 累计收益总额
     */
    private Long totalIncomeCents;

    /**
     * 待到账金额
     */
    private Long pendingIncomeCents;

    /**
     * 已到账可展示金额
     */
    private Long availableIncomeCents;

    /**
     * 已结算金额
     */
    private Long settledIncomeCents;

    /**
     * 已冲正金额
     */
    private Long reversedIncomeCents;

    /**
     * 营销主管管理奖单笔金额，默认1000元
     */
    private Long managerBonusCents;

    /**
     * 营销主管累计管理奖
     */
    private Long managerBonusTotalCents;

    /**
     * 里程碑累计奖励金额
     */
    private Long milestoneRewardTotalCents;

    /**
     * 更新时间
     */
    @TableField(fill = FieldFill.UPDATE)
    private LocalDateTime updateTime;

    /**
     * 最后一次汇总计算时间
     */
    private LocalDateTime lastCalcTime;


}
