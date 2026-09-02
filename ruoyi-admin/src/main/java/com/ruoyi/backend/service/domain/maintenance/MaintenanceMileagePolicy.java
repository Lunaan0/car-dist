package com.ruoyi.backend.service.domain.maintenance;

/**
 * 车辆保养里程规则。
 *
 * <p>该类只处理里程和规则参数，不访问数据库、不发送通知，也不读取当前用户。
 * 目标里程必须严格大于当前里程，避免车辆已经超期时重复生成一个已经失效的目标。</p>
 */
public final class MaintenanceMileagePolicy {
    private MaintenanceMileagePolicy() {
    }

    /**
     * 计算严格大于当前里程的下一个保养目标。
     * 缺少规则参数时返回 {@code null}，由应用层决定将计划置为待确认。
     */
    public static Integer nextTarget(Integer firstMileageKm, Integer intervalKm, Integer currentMileageKm) {
        if (firstMileageKm == null || intervalKm == null || firstMileageKm <= 0 || intervalKm <= 0) {
            return null;
        }
        long current = currentMileageKm == null ? -1L : currentMileageKm.longValue();
        long target = firstMileageKm.longValue();
        if (target <= current) {
            long skippedIntervals = (current - target) / intervalKm + 1L;
            target += skippedIntervals * intervalKm;
        }
        if (target > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("厂家保养规则计算出的目标里程超出系统范围");
        }
        return (int) target;
    }

    /**
     * 剩余里程等于阈值、等于零或已经超期时，都属于提醒区间。
     */
    public static boolean withinReminderThreshold(Integer currentMileageKm,
                                                   Integer targetMileageKm,
                                                   Integer thresholdKm) {
        return currentMileageKm != null && targetMileageKm != null && thresholdKm != null && thresholdKm >= 0
            && targetMileageKm - currentMileageKm <= thresholdKm;
    }
}
