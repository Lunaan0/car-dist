package com.ruoyi.server.support;

import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/**
 * 技师自主接单的评分时段规则。
 *
 * <p>规则故意集中在这里，待接列表、直接抢单和自动派单可以共享完全相同的时间边界。
 * 评分没有评价时由调用方传入 null，本服务统一按 0 分比较；缺少创建时间的历史订单按已超过
 * 五分钟处理，避免部署后遗留订单永远卡在待接状态。</p>
 */
@Component
public class TechnicianOrderPriorityPolicy {
    public static final BigDecimal FIRST_MINUTE_MINIMUM_RATING = BigDecimal.valueOf(4);
    public static final BigDecimal SECOND_MINUTE_MINIMUM_RATING = BigDecimal.valueOf(3);
    public static final BigDecimal THIRD_MINUTE_MINIMUM_RATING = BigDecimal.valueOf(2);
    public static final Duration AUTO_DISPATCH_AFTER = Duration.ofMinutes(5);

    /**
     * 返回当前订单对自主接单要求的最低评分；返回 null 表示已经开放给所有评分的技师。
     */
    public BigDecimal requiredRating(Date createdAt, LocalDateTime now) {
        long waitingSeconds = waitingSeconds(createdAt, now);
        if (waitingSeconds >= Duration.ofMinutes(3).getSeconds()) {
            return null;
        }
        if (waitingSeconds >= Duration.ofMinutes(2).getSeconds()) {
            return THIRD_MINUTE_MINIMUM_RATING;
        }
        if (waitingSeconds >= Duration.ofMinutes(1).getSeconds()) {
            return SECOND_MINUTE_MINIMUM_RATING;
        }
        return FIRST_MINUTE_MINIMUM_RATING;
    }

    public boolean canClaim(BigDecimal rating, Date createdAt, LocalDateTime now) {
        BigDecimal required = requiredRating(createdAt, now);
        return required == null || normalizeRating(rating).compareTo(required) >= 0;
    }

    /** 缺少创建时间的历史待接订单按超时订单进入自动派单扫描。 */
    public boolean isAutoDispatchDue(Date createdAt, LocalDateTime now) {
        return createdAt == null || waitingSeconds(createdAt, now) >= AUTO_DISPATCH_AFTER.getSeconds();
    }

    public BigDecimal normalizeRating(BigDecimal rating) {
        return rating == null ? BigDecimal.ZERO : rating;
    }

    public long waitingSeconds(Date createdAt, LocalDateTime now) {
        if (createdAt == null || now == null) {
            return AUTO_DISPATCH_AFTER.getSeconds();
        }
        LocalDateTime created = LocalDateTime.ofInstant(createdAt.toInstant(), ZoneId.systemDefault());
        if (created.isAfter(now)) {
            return 0L;
        }
        return Math.max(0L, Duration.between(created, now).getSeconds());
    }
}
