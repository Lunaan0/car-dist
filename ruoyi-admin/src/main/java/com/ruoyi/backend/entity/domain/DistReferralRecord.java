package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 统一推介记录表（推车+推门店）
 * </p>
 *
 * @author author
 * @since 2026-07-03
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_referral_record")
public class DistReferralRecord extends BaseEntity {

    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 推介业务号，保证一条推介只建一条记录
     */
    private String businessNo;

    /**
     * 推荐人ID
     */
    private Long referrerId;

    /**
     * 推荐发生时冻结的来源门店。区域公司资格只认门店直推关系，不能在结算时根据当前账号反推。
     */
    private Long referrerStoreId;

    /** 下单时冻结的推荐人角色，后续调岗、停用均不改变本订单奖励口径。 */
    private String referrerRoleSnapshot;

    /** 下单时冻结的推广渠道：owner_direct/salesman_direct/store_direct/agent_direct。 */
    private String referralChannel;

    /** 下单时的推广资格快照，后续资格变化不倒灌已创建订单。 */
    private Boolean rewardEligibleAtOrder;

    /** 区域公司资格申请预占的申请 ID；仅用于并发防重，不代表已经兑换。 */
    private Long promotionReservedApplicationId;

    /** 区域公司资格已经消费该推荐门店的申请 ID；消费后不因门店状态变化回滚。 */
    private Long promotionConsumedApplicationId;

    /**
     * 触发本次推介的推广码
     */
    private String promotionCode;

    /** 下单时冻结的推广资格来源定金订单。 */
    private Long qualificationOrderId;

    /** CASH / LOAN_OFFSET / CASH_CONVERTED，定金到账时冻结。 */
    private String rewardMode;

    /** 奖励状态机规则版本。 */
    private String ruleVersion;

    /**
     * 绑定推广关系时的新注册用户ID
     */
    private Long bindUserId;

    /**
     * 绑定推广关系时间
     */
    private LocalDateTime bindTime;

    /**
     * 推介类型(car=推车, store=推门店)
     */
    private String referralType;

    /**
     * 被推荐客户ID
     */
    private Long refereeUserId;

    /**
     * 被推荐门店ID
     */
    private Long refereeStoreId;

    /**
     * 被推荐人姓名/门店联系人
     */
    private String refereeName;

    /**
     * 手机号
     */
    private String refereePhone;

    /**
     * 关联订单ID
     */
    private Long orderId;

    /**
     * 订单编号
     */
    private String orderNo;

    /**
     * 购买车型
     */
    private String carModelName;

    /**
     * 下单到账金额(分)
     */
    private Long orderBonusCents;

    /**
     * 下单奖励已发放(0否1是)
     */
    private Integer orderBonusPaid;

    /**
     * 下单奖励触发时间
     */
    private LocalDateTime orderPaidTime;

    /**
     * 提车补发金额(分)
     */
    private Long deliveryBonusCents;

    /**
     * 提车奖励已发放(0否1是)
     */
    private Integer deliveryBonusPaid;

    /**
     * 提车完成时间
     */
    private LocalDateTime deliveryTime;

    /**
     * 门店名称
     */
    private String storeName;

    /**
     * 门店是否已签约(0否1是)
     */
    private Integer storeSigned;

    /**
     * 门店签约成功时间
     */
    private LocalDateTime storeSignedTime;

    /**
     * 总奖励金额(分)
     */
    private Long totalBonusCents;

    /**
     * 全部已发放(0否1是)
     */
    private Integer bonusPaid;

    /**
     * 全部到账时间
     */
    private LocalDateTime paidAt;

    /**
     * 取消时间
     */
    private LocalDateTime cancelledTime;

    /**
     * 状态(pending/ordered/delivered/completed/cancelled)
     */
    private String status;

    /**
     * 结算状态 pending/partial/settled/reversed/cancelled
     */
    private String settleStatus;

    /**
     * 是否已计入里程碑台数
     */
    private Integer milestoneCounted;

    /**
     * 最近一笔收益流水ID
     */
    private Long lastIncomeDetailId;

    /**
     * 创建推介记录时的规则快照
     */
    private String ruleSnapshot;

}
