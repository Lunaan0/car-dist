package com.ruoyi.backend.task;

import com.ruoyi.backend.service.InsuranceRenewalNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每日扫描门店已交付车辆的续保提醒。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InsuranceRenewalNotificationTask {

    private final InsuranceRenewalNotificationService insuranceRenewalNotificationService;

    /** 默认每天 09:00 扫描；事件入 Outbox 后由消费者可靠派发。 */
    // 显式指定业务时区，避免生产环境 JVM 使用 UTC 等默认时区时在错误日期进入提醒窗口。
    @Scheduled(cron = "${dist.insurance-renewal.cron:0 0 9 * * ?}",
        zone = "${dist.insurance-renewal.time-zone:Asia/Shanghai}")
    public void enqueueRenewalNotifications() {
        try {
            insuranceRenewalNotificationService.enqueueDueNotifications();
        } catch (Exception ex) {
            log.error("扫描续保自动提醒失败", ex);
        }
    }
}
