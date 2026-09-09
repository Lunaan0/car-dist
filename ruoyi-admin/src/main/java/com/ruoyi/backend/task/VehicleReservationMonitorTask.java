package com.ruoyi.backend.task;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 预占库存只做监控，不做自动释放。
 *
 * <p>释放必须经过后台退款/取消按钮，避免定时任务在合同签署或支付回调边界误释放车辆。
 * 这里按预占时间输出聚合告警，后台仍可通过库存状态=reserved 查询明细。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VehicleReservationMonitorTask {

    private final JdbcTemplate jdbcTemplate;

    @Scheduled(cron = "${dist.vehicle-reservation.monitor-cron:0 */5 * * * ?}")
    public void reportLongReservedVehicles() {
        Integer thresholdHours;
        try {
            thresholdHours = jdbcTemplate.queryForObject(
                "SELECT CAST(COALESCE(NULLIF(config_value, ''), '48') AS UNSIGNED) "
                    + "FROM sys_config WHERE config_key = 'dist.vehicle.reservation.monitor-hours' LIMIT 1",
                Integer.class);
        } catch (DataAccessException ex) {
            // 配置尚未初始化时使用固定阈值；监控不能影响主交易流程。
            thresholdHours = 48;
        }
        int hours = thresholdHours == null || thresholdHours <= 0 ? 48 : thresholdHours;
        Long count = jdbcTemplate.queryForObject(
            "SELECT COUNT(1) FROM car_vehicle "
                + "WHERE inventory_status = 'reserved' AND reserved_time IS NOT NULL "
                + "AND reserved_time <= DATE_SUB(NOW(), INTERVAL ? HOUR)",
            Long.class, hours);
        if (count != null && count > 0) {
            log.warn("发现长期预占车辆 {} 台，超过 {} 小时；请在后台核对订单并手工释放/退款", count, hours);
        }
    }
}
