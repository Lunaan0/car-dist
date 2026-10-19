package com.ruoyi.server.mapper;

import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;

/**
 * <p>
 * 统一推介记录表（推车+推门店） Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-03
 */
public interface DistReferralRecordMapper extends BaseMapper<DistReferralRecord> {

    /**
     * 统计有效车辆推荐数量。订单推荐按订单去重，没有订单的历史绑定记录按记录 ID 去重。
     */
    @Select("""
        SELECT COUNT(DISTINCT CASE
            WHEN r.order_id IS NULL THEN CONCAT('record:', r.id)
            ELSE CONCAT('order:', r.order_id)
        END)
        FROM dist_referral_record r
        WHERE r.referrer_id = #{referrerId}
          AND r.referral_type = 'car'
          AND (r.status IS NULL OR r.status NOT IN ('cancelled', 'refunded'))
          AND (r.settle_status IS NULL OR r.settle_status <> 'reversed')
        """)
    long countValidVehicleReferrals(@Param("referrerId") Long referrerId);

    /** 统计贷款结清里程碑周期内完成合同、尾款和交付的有效推荐订单。 */
    @Select("""
        SELECT COUNT(DISTINCT o.id)
        FROM dist_referral_record r
        INNER JOIN car_order o ON o.id = r.order_id
        WHERE r.referrer_id = #{referrerId}
          AND r.referral_type = 'car'
          AND o.order_type = 'new_car'
          AND o.contract_signed_time IS NOT NULL
          AND o.final_payment_paid_time IS NOT NULL
          AND o.delivered_time IS NOT NULL
          AND o.delivered_time >= #{windowStart}
          AND o.delivered_time <= #{windowEnd}
          AND o.order_status NOT IN ('canceled', 'skipped')
          AND o.cancelled_time IS NULL
          AND COALESCE(o.commission_eligible, 1) = 1
          AND (r.status IS NULL OR r.status NOT IN ('cancelled', 'refunded'))
          AND (r.settle_status IS NULL OR r.settle_status <> 'reversed')
        """)
    long countLoanSettlementQualifiedOrders(@Param("referrerId") Long referrerId,
                                            @Param("windowStart") LocalDateTime windowStart,
                                            @Param("windowEnd") LocalDateTime windowEnd);

    /** 统计结清资格周期内已被月供抵扣申请预占或使用的推荐订单数。 */
    @Select("""
        SELECT COUNT(DISTINCT o.id)
        FROM dist_referral_record r
        INNER JOIN car_order o ON o.id = r.order_id
        INNER JOIN dist_loan_referral_benefit b
          ON b.referral_record_id = r.id
         AND b.beneficiary_user_id = r.referrer_id
         AND b.reward_mode = 'LOAN_OFFSET'
         AND b.benefit_status IN ('review_pending', 'finance_pending', 'fulfilled',
                                  'merged_settlement', 'settlement_fulfilled', 'debt')
        WHERE r.referrer_id = #{referrerId}
          AND r.referral_type = 'car'
          AND o.order_type = 'new_car'
          AND o.contract_signed_time IS NOT NULL
          AND o.final_payment_paid_time IS NOT NULL
          AND o.delivered_time IS NOT NULL
          AND o.delivered_time >= #{windowStart}
          AND o.delivered_time <= #{windowEnd}
          AND o.order_status NOT IN ('canceled', 'skipped')
          AND o.cancelled_time IS NULL
          AND COALESCE(o.commission_eligible, 1) = 1
          AND (r.status IS NULL OR r.status NOT IN ('cancelled', 'refunded'))
          AND (r.settle_status IS NULL OR r.settle_status <> 'reversed')
        """)
    long countLoanSettlementOccupiedOffsetOrders(@Param("referrerId") Long referrerId,
                                                 @Param("windowStart") LocalDateTime windowStart,
                                                 @Param("windowEnd") LocalDateTime windowEnd);

    /**
     * 统计当前用户推荐的有效新车订单数。
     *
     * <p>资格口径是“3 张已支付订金的有效新车订单”。同一车主的多张独立订单可以累计，
     * 但每张订单只能计一次；推荐人仅限车主或业务员，整单取消、退款和已冲正推荐记录均不计入。</p>
     */
    @Select("""
        SELECT COUNT(DISTINCT o.id)
        FROM dist_referral_record r
        INNER JOIN car_order o ON o.id = r.order_id
        INNER JOIN dist_user promoter ON promoter.id = r.referrer_id
          AND promoter.role_type IN ('owner', 'salesman')
        INNER JOIN dist_user referred_owner
          ON referred_owner.id = COALESCE(o.customer_user_id, o.user_id)
          AND (referred_owner.role_type = 'owner' OR referred_owner.owner_wechat_enabled = 1)
        WHERE r.referrer_id = #{promoterUserId}
          AND r.referral_type = 'car'
          AND COALESCE(o.customer_user_id, o.user_id) <> #{promoterUserId}
          AND o.order_type = 'new_car'
          AND o.deposit_paid_time IS NOT NULL
          AND o.order_status NOT IN ('canceled', 'skipped')
          AND o.cancelled_time IS NULL
          AND COALESCE(o.commission_eligible, 1) = 1
          AND (r.status IS NULL OR r.status NOT IN ('cancelled', 'refunded'))
          AND (r.settle_status IS NULL OR r.settle_status <> 'reversed')
        """)
    long countMarketingManagerQualifiedOrders(@Param("promoterUserId") Long promoterUserId);

    /**
     * 统计门店推广的有效新车订单。门店升级代理必须使用门店账号自身的推广归因，
     * 不得复用营销主管统计（后者仅允许 owner/salesman 角色）。
     */
    @Select("""
        SELECT COUNT(DISTINCT o.id)
        FROM dist_referral_record r
        INNER JOIN car_order o ON o.id = r.order_id
        INNER JOIN dist_user promoter ON promoter.id = r.referrer_id
          AND promoter.role_type = 'store'
          AND promoter.store_id = #{storeId}
        WHERE r.referrer_id = #{promoterUserId}
          AND r.referral_type = 'car'
          AND o.store_id = #{storeId}
          AND o.order_type = 'new_car'
          AND (o.deposit_paid_time IS NOT NULL OR o.delivered_time IS NOT NULL)
          AND o.order_status NOT IN ('canceled', 'cancelled', 'skipped')
          AND o.cancelled_time IS NULL
          AND COALESCE(o.commission_eligible, 1) = 1
          AND (r.status IS NULL OR r.status NOT IN ('cancelled', 'refunded'))
          AND (r.settle_status IS NULL OR r.settle_status <> 'reversed')
        """)
    long countStoreQualifiedOrders(@Param("promoterUserId") Long promoterUserId,
                                   @Param("storeId") Long storeId);
}
