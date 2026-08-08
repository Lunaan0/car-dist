package com.ruoyi.backend.task;

import com.ruoyi.backend.service.IDistOpsAlertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DistOpsAlertRefreshTask {

    private final IDistOpsAlertService distOpsAlertService;

    @Scheduled(cron = "${dist.ops-warning.cron:0 0/5 * * * ?}")
    public void refreshWarnings() {
        try {
            distOpsAlertService.refreshWarnings();
        } catch (Exception ex) {
            log.error("定时刷新异常预警失败", ex);
        }
    }
}
