package com.ruoyi.common.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** 金额单位转换与空值归一化工具。 */
public final class MoneyUtils {

    private static final BigDecimal CENTS_PER_YUAN = BigDecimal.valueOf(100);

    private MoneyUtils() {
    }

    /** 将以分为单位的整数金额转换为两位小数的元；空值按零处理。 */
    public static BigDecimal centsToYuan(Long cents) {
        if (cents == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(cents).divide(CENTS_PER_YUAN, 2, RoundingMode.HALF_UP);
    }

    /** 将可空金额归一化为非空值，避免聚合计算散落重复判空。 */
    public static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
