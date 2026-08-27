package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistReferralReward;
import com.ruoyi.backend.mapper.DistReferralRewardMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 从现金收益明细和推荐事实重建旧汇总表。
 *
 * <p>dist_referral_income_detail、dist_referral_record 才是权威数据；dist_referral_reward
 * 只保留兼容旧页面的可重建投影，任何漏事件都能由定时对账恢复。</p>
 */
@Service
@RequiredArgsConstructor
public class ReferralIncomeProjectionService {

    private final DistReferralIncomeDetailService incomeDetailService;
    private final DistReferralRecordService referralRecordService;
    private final DistReferralRewardMapper rewardMapper;

    public Projection calculate(Long userId) {
        if (userId == null) return Projection.empty();
        List<DistReferralIncomeDetail> incomes = incomeDetailService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getUserId, userId));
        List<DistReferralRecord> records = referralRecordService.list(
            new LambdaQueryWrapper<DistReferralRecord>()
                .eq(DistReferralRecord::getReferrerId, userId));

        long pending = sum(incomes, "pending");
        long available = sum(incomes, "available");
        long settled = sum(incomes, "settled");
        long reversed = incomes.stream()
            .filter(item -> "reversed".equals(item.getIncomeStatus()) || "cancelled".equals(item.getIncomeStatus()))
            .mapToLong(item -> Math.abs(value(item.getAmountCents()))).sum();
        int carReferrals = (int) records.stream()
            .filter(item -> "car".equals(item.getReferralType()))
            .filter(item -> !isCancelled(item)).count();
        int carDelivered = (int) records.stream()
            .filter(item -> "car".equals(item.getReferralType()))
            .filter(item -> List.of("delivered", "completed").contains(item.getStatus()))
            .filter(item -> !isCancelled(item)).count();
        int stores = (int) records.stream()
            .filter(item -> "store".equals(item.getReferralType()))
            .filter(item -> Integer.valueOf(1).equals(item.getStoreSigned()))
            .filter(item -> !isCancelled(item)).count();
        return new Projection(pending + available + settled, pending, available, settled, reversed,
            carReferrals, carDelivered, stores);
    }

    @Transactional(rollbackFor = Exception.class)
    public void rebuildUser(Long userId) {
        if (userId == null) return;
        Projection projection = calculate(userId);
        if (rewardMapper.selectById(userId) != null) {
            updateProjection(userId, projection);
            return;
        }
        DistReferralReward reward = new DistReferralReward();
        reward.setUserId(userId);
        applyProjection(reward, projection);
        try {
            rewardMapper.insert(reward);
        } catch (DuplicateKeyException concurrent) {
            updateProjection(userId, projection);
        }
    }

    private void updateProjection(Long userId, Projection projection) {
        rewardMapper.update(null, new LambdaUpdateWrapper<DistReferralReward>()
            .eq(DistReferralReward::getUserId, userId)
            .set(DistReferralReward::getTotalIncomeCents, projection.totalIncomeCents())
            .set(DistReferralReward::getPendingIncomeCents, projection.pendingIncomeCents())
            .set(DistReferralReward::getAvailableIncomeCents, projection.availableIncomeCents())
            .set(DistReferralReward::getSettledIncomeCents, projection.settledIncomeCents())
            .set(DistReferralReward::getReversedIncomeCents, projection.reversedIncomeCents())
            .set(DistReferralReward::getCarReferralCnt, projection.carReferralCount())
            .set(DistReferralReward::getCarDeliveredCnt, projection.carDeliveredCount())
            .set(DistReferralReward::getStoreReferredCnt, projection.storeReferredCount())
            .set(DistReferralReward::getTotalReferred,
                projection.carDeliveredCount() + projection.storeReferredCount())
            .set(DistReferralReward::getLastCalcTime, LocalDateTime.now()));
    }

    private void applyProjection(DistReferralReward reward, Projection projection) {
        reward.setTotalIncomeCents(projection.totalIncomeCents());
        reward.setPendingIncomeCents(projection.pendingIncomeCents());
        reward.setAvailableIncomeCents(projection.availableIncomeCents());
        reward.setSettledIncomeCents(projection.settledIncomeCents());
        reward.setReversedIncomeCents(projection.reversedIncomeCents());
        reward.setCarReferralCnt(projection.carReferralCount());
        reward.setCarDeliveredCnt(projection.carDeliveredCount());
        reward.setStoreReferredCnt(projection.storeReferredCount());
        reward.setTotalReferred(projection.carDeliveredCount() + projection.storeReferredCount());
        reward.setLastCalcTime(LocalDateTime.now());
    }

    /** Outbox事件完成后只刷新本业务涉及的受益人，避免每三秒全表扫描。 */
    @Transactional(rollbackFor = Exception.class)
    public void rebuildAffected(BusinessOutbox event) {
        if (event == null || event.getAggregateId() == null) return;
        if ("INCOME_PROJECTION_REFRESH_REQUESTED".equals(event.getEventType())) {
            rebuildStoreAffected(event.getAggregateId());
            return;
        }
        Long businessId = event.getAggregateId();
        Set<Long> userIds = new HashSet<>();
        incomeDetailService.list(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .and(query -> query.eq(DistReferralIncomeDetail::getOrderId, businessId)
                .or().eq(DistReferralIncomeDetail::getStoreId, businessId)))
            .stream().map(DistReferralIncomeDetail::getUserId).filter(java.util.Objects::nonNull)
            .forEach(userIds::add);
        referralRecordService.list(new LambdaQueryWrapper<DistReferralRecord>()
            .and(query -> query.eq(DistReferralRecord::getOrderId, businessId)
                .or().eq(DistReferralRecord::getRefereeStoreId, businessId)))
            .stream().map(DistReferralRecord::getReferrerId).filter(java.util.Objects::nonNull)
            .forEach(userIds::add);
        userIds.forEach(this::rebuildUser);
    }

    /**
     * 门店合作合同的签署事件以合同记录为聚合，不能复用订单/门店混合查询。派生刷新事件改为
     * 门店聚合后，仅查询该门店关联的收益和荐店记录，避免合同记录 ID 被误当作门店 ID。
     */
    @Transactional(rollbackFor = Exception.class)
    public void rebuildStoreAffected(Long storeId) {
        if (storeId == null) return;
        Set<Long> userIds = new HashSet<>();
        incomeDetailService.list(new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getStoreId, storeId))
            .stream().map(DistReferralIncomeDetail::getUserId).filter(java.util.Objects::nonNull)
            .forEach(userIds::add);
        referralRecordService.list(new LambdaQueryWrapper<DistReferralRecord>()
                .eq(DistReferralRecord::getRefereeStoreId, storeId))
            .stream().map(DistReferralRecord::getReferrerId).filter(java.util.Objects::nonNull)
            .forEach(userIds::add);
        userIds.forEach(this::rebuildUser);
    }

    /** 周期性全量重建，修复人工数据导入、历史漏事件或中途失败造成的投影偏差。 */
    @Transactional(rollbackFor = Exception.class)
    public void rebuildAll() {
        Set<Long> userIds = new HashSet<>();
        incomeDetailService.list().stream().map(DistReferralIncomeDetail::getUserId)
            .filter(java.util.Objects::nonNull).forEach(userIds::add);
        referralRecordService.list().stream().map(DistReferralRecord::getReferrerId)
            .filter(java.util.Objects::nonNull).forEach(userIds::add);
        userIds.forEach(this::rebuildUser);
    }

    private long sum(List<DistReferralIncomeDetail> incomes, String status) {
        return incomes.stream().filter(item -> status.equals(item.getIncomeStatus()))
            .mapToLong(item -> value(item.getAmountCents())).sum();
    }

    private boolean isCancelled(DistReferralRecord record) {
        return "cancelled".equals(record.getStatus()) || "reversed".equals(record.getSettleStatus());
    }

    private long value(Long amount) {
        return amount == null ? 0L : amount;
    }

    public record Projection(long totalIncomeCents, long pendingIncomeCents,
                             long availableIncomeCents, long settledIncomeCents,
                             long reversedIncomeCents, int carReferralCount,
                             int carDeliveredCount, int storeReferredCount) {
        public static Projection empty() {
            return new Projection(0L, 0L, 0L, 0L, 0L, 0, 0, 0);
        }
    }
}
