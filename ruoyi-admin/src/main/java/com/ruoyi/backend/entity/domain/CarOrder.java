package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;

import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.enums.SettlementStatus;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 分销订单表
 * </p>
 *
 * @author author
 * @since 2026-07-03
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("car_order")
public class CarOrder extends BaseEntity {


    /**
     * 订单ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 订单编号
     */
    private String orderNo;

    /**
     * 车主端下单幂等键，与 user_id 组成唯一约束，避免重复提交生成多张订单。
     */
    private String clientRequestId;

    /**
     * 下单人分销用户ID
     */
    private Long userId;

    /**
     * 购车客户分销用户ID（车主）
     */
    private Long customerUserId;

    /**
     * 推广人dist_user.id（下单时锁定的推广来源）
     */
    private Long referrerUserId;

    /**
     * 所属门店ID
     */
    private Long storeId;

    /** 免费车资格兑换记录；数据库唯一约束保证一份资格只能绑定一张订单。 */
    private Long freeCarRedemptionId;

    /**
     * 后台经办账号，关联 sys_user.user_id；APP 下单后为空，后台领取或分派后写入。
     */
    private Long handlerSysUserId;

    /**
     * 后台经办部门，关联 sys_dept.dept_id，供 RuoYi 角色数据范围过滤使用。
     */
    private Long handlerDeptId;

    /**
     * 订单类型：new_car-新车, accessory-配件, service-服务
     */
    private String orderType;

    /**
     * 付款方式：full-全款, loan-贷款, free_car-免费车（仅赠车兑换订单使用）
     */
    private PaymentType paymentType;

    /**
     * 订单状态：pending-待处理, processing-处理中, completed-已完成, cancelled-已取消
     */
    private CarOrderStatus orderStatus;

    /**
     * 确认下单成功时间
     */
    private LocalDateTime orderPaidTime;

    /** 固定购车定金，单位为分。 */
    private Long depositAmountCents;

    /** 定金渠道支付成功时间。 */
    private LocalDateTime depositPaidTime;

    /** 全款尾款或按揭首付差额支付成功时间。 */
    private LocalDateTime finalPaymentPaidTime;

    /** 综合购车合同完成全部签署并归档后的生效时间。 */
    private LocalDateTime contractSignedTime;

    /**
     * 购车细粒度阶段，用于串联定金、合同、资料、尾款、配车和交付。
     */
    private String purchaseStage;

    /**
     * 提车完成时间
     */
    private LocalDateTime deliveredTime;

    /**
     * 结清贷款时间
     */
    private LocalDateTime clearLoanTime;

    /**
     * 订单取消时间
     */
    private LocalDateTime cancelledTime;

    /**
     * 佣金结算状态：unsettled-未结算, settled-已结算
     */
    private SettlementStatus commissionStatus;

    /** 免费赠车等特殊订单必须在所有收益入口统一跳过。 */
    private Boolean commissionEligible;

    /** 分佣排除原因，当前免费车兑换使用 FREE_CAR_REDEMPTION。 */
    private String commissionExclusionReason;

    /**
     * 车辆交付服务费（单位：分，独立于六级分润）
     */
    private Long serviceFee;

    /**
     * 实际完成交付的门店正式员工 dist_user.id。
     * 该归属随交付费一同冻结，不能按事后人员关系重算。
     */
    private Long deliveryBeneficiaryUserId;

    /**
     * 服务费结算状态：unsettled-未结算, settled-已结算（独立于佣金）
     */
    private SettlementStatus serviceFeeStatus;

    /**
     * 订单总金额（单位：分）
     */
    private Long totalAmount;

    /** 后台订单中心隐藏标志：0 显示，1 隐藏；不影响用户端、支付、分佣和财务查询。 */
    private String adminDeleted;

}
