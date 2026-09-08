package com.ruoyi.backend.utils;

import com.ruoyi.common.exception.ServiceException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * APP 自然日查询范围的统一校验和边界转换。
 *
 * <p>前端传入的结束日期是用户可见的自然日，因此查询 SQL 统一使用“结束日期次日零点”
 * 作为排他上界，避免把结束日当天的记录漏掉。</p>
 */
public final class AppDateRangeUtils {

    private static final long MAX_INCLUSIVE_DAYS = 366L;

    private AppDateRangeUtils() {
    }

    /** 返回日期范围是否为空或满足完整、顺序和跨度约束。 */
    public static boolean isValid(LocalDate beginDate, LocalDate endDate) {
        if (beginDate == null && endDate == null) {
            return true;
        }
        if (beginDate == null || endDate == null || beginDate.isAfter(endDate)) {
            return false;
        }
        return ChronoUnit.DAYS.between(beginDate, endDate) + 1 <= MAX_INCLUSIVE_DAYS;
    }

    /** 服务层使用的强校验，避免内部调用绕过 Controller 参数校验。 */
    public static void validate(LocalDate beginDate, LocalDate endDate) {
        if (beginDate == null && endDate == null) {
            return;
        }
        if (beginDate == null || endDate == null) {
            throw new ServiceException("开始日期和结束日期必须同时传入");
        }
        if (beginDate.isAfter(endDate)) {
            throw new ServiceException("开始日期不能晚于结束日期");
        }
        if (ChronoUnit.DAYS.between(beginDate, endDate) + 1 > MAX_INCLUSIVE_DAYS) {
            throw new ServiceException("查询日期跨度不能超过366天");
        }
    }

    public static LocalDateTime beginTime(LocalDate beginDate) {
        return beginDate == null ? null : beginDate.atStartOfDay();
    }

    public static LocalDateTime endTimeExclusive(LocalDate endDate) {
        return endDate == null ? null : endDate.plusDays(1).atStartOfDay();
    }
}
