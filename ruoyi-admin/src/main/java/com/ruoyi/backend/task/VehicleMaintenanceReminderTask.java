package com.ruoyi.backend.task;

import com.ruoyi.backend.service.VehicleMaintenancePlanService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 对已存人工里程执行保养提醒补偿检查，不估算也不采集车辆里程。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VehicleMaintenanceReminderTask {
    private final VehicleMaintenancePlanService service;

    @Scheduled(cron = "${dist.vehicle-maintenance.reconcile.cron:0 15 * * * ?}",
        zone = "${dist.vehicle-maintenance.reconcile.time-zone:Asia/Shanghai}")
    public void reconcile() {
        try {
            int affected = service.reconcileDuePlans(200);
            if (affected > 0) log.info("车辆保养提醒补偿入队 {} 条", affected);
        } catch (Exception exception) {
            log.error("车辆保养提醒补偿检查失败", exception);
        }
    }
}
