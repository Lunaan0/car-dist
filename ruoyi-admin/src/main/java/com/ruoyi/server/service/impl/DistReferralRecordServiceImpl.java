package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistReferralRecordService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.mapper.DistReferralRecordMapper;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;

/**
 * 车主转介绍业务事件 CRUD 服务。
 *
 * <p>转介绍记录与收益流水是不同业务事实；该类提供记录持久化能力，并统一维护由记录字段推导出的业务阶段。
 * 奖励金额与结算口径仍由奖励服务维护。</p>
 */
@Service
public class DistReferralRecordServiceImpl extends ServiceImpl<DistReferralRecordMapper, DistReferralRecord> implements IDistReferralRecordService {

    private static final String REFERRAL_TYPE_STORE = "store";
    private static final String STATUS_CANCELLED = "cancelled";
    private static final String STAGE_PENDING = "pending";
    private static final String STAGE_COMPLETED = "completed";

    /**
     * 返回营销主管申请使用的实时有效订单数。
     *
     * <p>该统计同时适用于车主和业务员推荐人；角色只决定推广资格如何取得，不改变
     * “三张已支付订金的有效新车订单”口径，不要求签合同、付尾款或完成交付。</p>
     */
    public int countMarketingManagerQualifiedOrders(Long promoterUserId) {
        if (promoterUserId == null) {
            return 0;
        }
        long count = baseMapper.countMarketingManagerQualifiedOrders(promoterUserId);
        return count > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) count;
    }

    public int countStoreQualifiedOrders(Long promoterUserId, Long storeId) {
        if (promoterUserId == null || storeId == null) return 0;
        return Math.toIntExact(baseMapper.countStoreQualifiedOrders(promoterUserId, storeId));
    }

    /**
     * 统计车主里程碑使用的有效车辆推荐数。该口径不要求交付，但会排除取消、退款和结算冲正，
     * 且同一订单只计一次；门店推荐天然不会进入查询结果。
     */
    public int countValidVehicleReferrals(Long referrerId) {
        if (referrerId == null) return 0;
        long count = baseMapper.countValidVehicleReferrals(referrerId);
        return count > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.max(count, 0L);
    }

    /** 返回指定生效周期内可用于贷款结清资格的有效推荐成交数。 */
    public long countLoanSettlementQualifiedOrders(Long referrerId, LocalDateTime windowStart,
                                                    LocalDateTime windowEnd) {
        if (referrerId == null || windowStart == null || windowEnd == null || windowEnd.isBefore(windowStart)) {
            return 0L;
        }
        return Math.max(0L, baseMapper.countLoanSettlementQualifiedOrders(referrerId, windowStart, windowEnd));
    }

    /** 统计与结清资格相同口径下已被月供抵扣申请占用的订单数。 */
    public long countLoanSettlementOccupiedOffsetOrders(Long referrerId, LocalDateTime windowStart,
                                                          LocalDateTime windowEnd) {
        if (referrerId == null || windowStart == null || windowEnd == null || windowEnd.isBefore(windowStart)) {
            return 0L;
        }
        return Math.max(0L, baseMapper.countLoanSettlementOccupiedOffsetOrders(referrerId, windowStart, windowEnd));
    }

    /**
     * 统计推荐人的指定业务阶段记录数。
     *
     * <p>业务阶段不是数据库 {@code status} 字段的简单等值判断：门店以是否签约为完成条件，
     * 购车推荐以是否交车为完成条件，并兼容历史记录中状态或奖励标记为空的情况。</p>
     */
    public int countByBusinessStage(Long referrerId, String stage) {
        if (!STAGE_PENDING.equals(stage) && !STAGE_COMPLETED.equals(stage)) {
            throw new IllegalArgumentException("推荐记录业务阶段无效: " + stage);
        }
        LambdaQueryWrapper<DistReferralRecord> query = new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, referrerId);
        applyBusinessStageFilter(query, stage);
        long count = count(query);
        return count > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) count;
    }

    /**
     * 给推荐记录查询追加统一的业务阶段条件，供分页列表和聚合统计共用。
     */
    public void applyBusinessStageFilter(LambdaQueryWrapper<DistReferralRecord> query, String stage) {
        if (stage == null || stage.isBlank()) {
            return;
        }
        query.and(wrapper -> wrapper.ne(DistReferralRecord::getStatus, STATUS_CANCELLED)
            .or().isNull(DistReferralRecord::getStatus));

        if (STAGE_COMPLETED.equals(stage)) {
            query.and(scope -> scope
                .and(store -> store.eq(DistReferralRecord::getReferralType, REFERRAL_TYPE_STORE)
                    .eq(DistReferralRecord::getStoreSigned, 1))
                .or(car -> car
                    .and(type -> type.ne(DistReferralRecord::getReferralType, REFERRAL_TYPE_STORE)
                        .or().isNull(DistReferralRecord::getReferralType))
                    .and(done -> done.in(DistReferralRecord::getStatus, "delivered", "completed")
                        .or().eq(DistReferralRecord::getDeliveryBonusPaid, 1))));
            return;
        }

        query.and(scope -> scope
            .and(store -> store.eq(DistReferralRecord::getReferralType, REFERRAL_TYPE_STORE)
                .and(notSigned -> notSigned.ne(DistReferralRecord::getStoreSigned, 1)
                    .or().isNull(DistReferralRecord::getStoreSigned)))
            .or(car -> car
                .and(type -> type.ne(DistReferralRecord::getReferralType, REFERRAL_TYPE_STORE)
                    .or().isNull(DistReferralRecord::getReferralType))
                .and(notDelivered -> notDelivered.notIn(DistReferralRecord::getStatus, "delivered", "completed")
                    .or().isNull(DistReferralRecord::getStatus))
                .and(notPaid -> notPaid.ne(DistReferralRecord::getDeliveryBonusPaid, 1)
                    .or().isNull(DistReferralRecord::getDeliveryBonusPaid))));
    }

    /**
     * 把持久化状态和完成标记折算成 App 使用的稳定业务状态码。
     */
    public String resolveBusinessStatus(DistReferralRecord record) {
        if (STATUS_CANCELLED.equals(record.getStatus())) {
            return STATUS_CANCELLED;
        }
        if (REFERRAL_TYPE_STORE.equals(record.getReferralType())) {
            return Integer.valueOf(1).equals(record.getStoreSigned()) ? "signed" : "pending_sign";
        }
        if ("delivered".equals(record.getStatus()) || "completed".equals(record.getStatus())
            || Integer.valueOf(1).equals(record.getDeliveryBonusPaid())) {
            return "delivered";
        }
        if (record.getOrderId() != null || "ordered".equals(record.getStatus())) {
            return "ordered";
        }
        return "pending_order";
    }
}
