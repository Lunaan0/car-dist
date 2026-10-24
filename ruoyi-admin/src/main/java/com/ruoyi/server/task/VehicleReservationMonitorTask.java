package com.ruoyi.server.task;

import com.ruoyi.server.service.VehicleReservationService;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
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

    private static final String MONITOR_HOURS_CONFIG_KEY = "dist.vehicle.reservation.monitor-hours";
    private static final int DEFAULT_MONITOR_HOURS = 48;

    private final ISysConfigService configService;
    private final VehicleReservationService vehicleReservationService;

    @Scheduled(cron = "${dist.vehicle-reservation.monitor-cron:0 */5 * * * ?}")
    public void reportLongReservedVehicles() {
        int hours = DEFAULT_MONITOR_HOURS;
        try {
            String configuredHours = configService.selectConfigByKey(MONITOR_HOURS_CONFIG_KEY);
            if (configuredHours != null && !configuredHours.isBlank()) {
                int parsedHours = Integer.parseInt(configuredHours.trim());
                if (parsedHours > 0) {
                    hours = parsedHours;
                }
            }
        } catch (DataAccessException | NumberFormatException ex) {
            // 配置缺失、读取失败或不是正整数时使用默认阈值，监控不改变车辆预占状态。
            log.warn("车辆预占监控阈值配置不可用，使用默认值 {} 小时", DEFAULT_MONITOR_HOURS, ex);
        }
        long count = vehicleReservationService.countLongReservedVehicles(hours);
        if (count > 0) {
            log.warn("发现长期预占车辆 {} 台，超过 {} 小时；请在后台核对订单并手工释放/退款", count, hours);
        }
    }
}
