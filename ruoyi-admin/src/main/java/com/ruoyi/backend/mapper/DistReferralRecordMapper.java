package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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
     * 统计当前用户推荐的有效购车客户数。
     *
     * <p>资格口径是“3 张完成交付的有效订单”。同一车主的多张独立订单可以累计，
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
          AND o.order_status = 'completed'
          AND o.contract_signed_time IS NOT NULL
          AND o.final_payment_paid_time IS NOT NULL
          AND o.delivered_time IS NOT NULL
          AND o.cancelled_time IS NULL
          AND (r.status IS NULL OR r.status NOT IN ('cancelled', 'refunded'))
          AND (r.settle_status IS NULL OR r.settle_status <> 'reversed')
        """)
    long countMarketingManagerQualifiedOrders(@Param("promoterUserId") Long promoterUserId);
}
