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
     * <p>资格口径是“3 位不同车主”，而不是同一车主拆成 3 张订单。推荐人仅限车主或业务员，
     * 被推荐人必须是推荐人之外的车主。全款订单完成后计入；贷款订单支付定金后计入；
     * 整单取消、退款和已冲正推荐记录均不计入。</p>
     */
    @Select("""
        SELECT COUNT(DISTINCT COALESCE(o.customer_user_id, o.user_id))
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
          AND ((o.payment_type = 'full' AND o.order_status = 'completed')
            OR (o.payment_type = 'loan' AND o.deposit_paid_time IS NOT NULL))
          AND o.order_status <> 'canceled'
          AND (r.status IS NULL OR r.status NOT IN ('cancelled', 'refunded'))
          AND (r.settle_status IS NULL OR r.settle_status <> 'reversed')
        """)
    long countMarketingManagerQualifiedOrders(@Param("promoterUserId") Long promoterUserId);
}
