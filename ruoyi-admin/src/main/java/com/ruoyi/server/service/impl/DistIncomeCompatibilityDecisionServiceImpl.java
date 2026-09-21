package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistIncomeCompatibilityDecisionService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistIncomeCompatibilityDecision;
import com.ruoyi.server.mapper.DistIncomeCompatibilityDecisionMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 收益兼容矩阵。
 *
 * <p>六级佣金、交付费和正式员工的业务员佣金允许叠加；同一推荐订单的现金奖励与月供权益互斥。
 * 唯一互斥项是“同一人既是订单直接推广人又是营销主管”时，保留推广现金奖励，
 * 不再给该人同单 1000 元下级管理奖。</p>
 */
@Service
public class DistIncomeCompatibilityDecisionServiceImpl
    extends ServiceImpl<DistIncomeCompatibilityDecisionMapper, DistIncomeCompatibilityDecision> implements IDistIncomeCompatibilityDecisionService {

    public static final String RULE_VERSION = "income_compatibility_v2";

    public boolean decide(Long orderId, Long beneficiaryUserId, String candidateIncomeType,
                          Long directPromoterUserId) {
        boolean excluded = "manager_bonus".equals(candidateIncomeType)
            && beneficiaryUserId != null
            && beneficiaryUserId.equals(directPromoterUserId);
        String decision = excluded ? "excluded" : "granted";
        String conflict = excluded ? "referral_cash_2000_3000" : null;
        String reason = excluded ? "DIRECT_PROMOTER_MANAGER_NO_SUBORDINATE_BONUS" : "COMPATIBLE";
        saveDecision(orderId, beneficiaryUserId, candidateIncomeType, decision, conflict, reason);
        return !excluded;
    }

    public List<Map<String, Object>> matrix() {
        return List.of(
            row("six_level_commission", "salesperson_commission", true, "正式员工可兼得业务员佣金"),
            row("six_level_commission", "delivery_service_fee", true, "分佣与实际交付费独立"),
            row("salesperson_commission", "manager_bonus", true, "正式员工可兼得"),
            row("delivery_service_fee", "manager_bonus", true, "正式员工可兼得"),
            row("referral_cash_2000_3000", "monthly_offset", false, "同一推荐订单在定金到账时二选一"),
            row("referral_cash_2000_3000", "loan_settlement", false, "贷款权益模式不再叠加现金奖励"),
            row("referral_cash_2000_3000", "manager_bonus", false, "同一人是直接推广人时不再拿同单1000元管理奖"),
            row("province_new_store_reward", "six_level_commission", true, "省级新店固定奖与分代佣金共存"),
            row("province_car_reward", "six_level_commission", true, "省级每车固定奖与分代佣金共存"),
            row("store_referral_10000", "store_referral_30000", false, "同一新店按推荐主体二选一")
        );
    }

    private void saveDecision(Long orderId, Long userId, String type, String decision,
                              String conflict, String reason) {
        DistIncomeCompatibilityDecision existing = getOne(
            new LambdaQueryWrapper<DistIncomeCompatibilityDecision>()
                .eq(DistIncomeCompatibilityDecision::getSourceOrderId, orderId)
                .eq(DistIncomeCompatibilityDecision::getBeneficiaryUserId, userId)
                .eq(DistIncomeCompatibilityDecision::getCandidateIncomeType, type)
                .eq(DistIncomeCompatibilityDecision::getRuleVersion, RULE_VERSION)
                .last("LIMIT 1"), false);
        if (existing != null) {
            return;
        }
        DistIncomeCompatibilityDecision entity = new DistIncomeCompatibilityDecision();
        entity.setSourceOrderId(orderId);
        entity.setBeneficiaryUserId(userId);
        entity.setCandidateIncomeType(type);
        entity.setDecision(decision);
        entity.setConflictIncomeType(conflict);
        entity.setReasonCode(reason);
        entity.setRuleVersion(RULE_VERSION);
        entity.setSnapshotJson("{\"directPromoterSamePerson\":"
            + ("excluded".equals(decision) ? "true" : "false") + "}");
        entity.setCreateTime(LocalDateTime.now());
        try {
            save(entity);
        } catch (DuplicateKeyException ignored) {
            // 数据库唯一键是并发事件重放时的最终幂等保障。
        }
    }

    private Map<String, Object> row(String left, String right, boolean compatible, String note) {
        return Map.of("incomeA", left, "incomeB", right,
            "compatible", compatible, "rule", note);
    }
}
