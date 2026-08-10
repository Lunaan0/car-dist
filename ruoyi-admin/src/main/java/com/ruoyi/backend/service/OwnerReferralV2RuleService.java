package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** 车主V2推荐规则读取与资格快照。 */
@Service
@RequiredArgsConstructor
public class OwnerReferralV2RuleService {

    public static final String RULE_VERSION = "owner_referral_v2";
    public static final String CUTOVER_KEY = "dist.referral.owner.v2.cutover";
    public static final String WINDOW_MONTHS_KEY = "dist.referral.owner.v2.window-months";
    public static final String TARGET_KEY = "dist.referral.owner.v2.milestone-target";
    public static final String PRICE_LIMIT_KEY = "dist.referral.owner.v2.car-price-limit-cents";

    private static final LocalDateTime DEFAULT_CUTOVER = LocalDateTime.of(2026, 8, 9, 0, 0);
    private static final int DEFAULT_WINDOW_MONTHS = 36;
    private static final int DEFAULT_TARGET = 10;
    private static final long DEFAULT_PRICE_LIMIT_CENTS = 20_000_000L;

    private final ISysConfigService configService;

    public RuleSnapshot currentRule() {
        return new RuleSnapshot(
            RULE_VERSION,
            intConfig(WINDOW_MONTHS_KEY, DEFAULT_WINDOW_MONTHS, 1, 120),
            intConfig(TARGET_KEY, DEFAULT_TARGET, 1, 100),
            longConfig(PRICE_LIMIT_KEY, DEFAULT_PRICE_LIMIT_CENTS, 1L, 1_000_000_000L));
    }

    public boolean isV2(LocalDateTime depositPaidTime) {
        return depositPaidTime != null && !depositPaidTime.isBefore(cutoverTime());
    }

    public RuleSnapshot snapshotFor(DistUserRole role) {
        RuleSnapshot current = currentRule();
        if (role == null || role.getReferralRuleVersion() == null) return current;
        return new RuleSnapshot(
            role.getReferralRuleVersion(),
            positiveOr(role.getReferralWindowMonths(), current.windowMonths()),
            positiveOr(role.getReferralMilestoneTarget(), current.milestoneTarget()),
            positiveOr(role.getReferralCarPriceLimitCents(), current.carPriceLimitCents()));
    }

    public void applyQualificationSnapshot(DistUserRole role) {
        RuleSnapshot rule = currentRule();
        role.setReferralRuleVersion(rule.version());
        role.setReferralWindowMonths(rule.windowMonths());
        role.setReferralMilestoneTarget(rule.milestoneTarget());
        role.setReferralCarPriceLimitCents(rule.carPriceLimitCents());
    }

    public LocalDateTime cutoverTime() {
        String configured = configService.selectConfigByKey(CUTOVER_KEY);
        if (configured == null || configured.isBlank()) return DEFAULT_CUTOVER;
        try {
            String value = configured.trim().replace(' ', 'T');
            return LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (RuntimeException exception) {
            throw new ServiceException("车主V2推荐规则切换时间配置不合法");
        }
    }

    private int intConfig(String key, int fallback, int min, int max) {
        long value = longConfig(key, fallback, min, max);
        return (int) value;
    }

    private long longConfig(String key, long fallback, long min, long max) {
        String configured = configService.selectConfigByKey(key);
        if (configured == null || configured.isBlank()) return fallback;
        try {
            long value = Long.parseLong(configured.trim());
            if (value < min || value > max) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException exception) {
            throw new ServiceException("车主V2推荐规则配置不合法：" + key);
        }
    }

    private int positiveOr(Integer value, int fallback) {
        return value != null && value > 0 ? value : fallback;
    }

    private long positiveOr(Long value, long fallback) {
        return value != null && value > 0L ? value : fallback;
    }

    public record RuleSnapshot(String version, int windowMonths, int milestoneTarget,
                               long carPriceLimitCents) { }
}
