package com.ruoyi.backend.task;

import com.ruoyi.backend.service.TechnicianOrderAutoDispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每 30 秒扫描一次超过五分钟仍未承接的维保、救援订单。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TechnicianOrderAutoDispatchTask {
    private final TechnicianOrderAutoDispatchService autoDispatchService;

    @Scheduled(cron = "${dist.service-order.auto-dispatch.cron:0/30 * * * * ?}",
        zone = "${dist.service-order.auto-dispatch.time-zone:Asia/Shanghai}")
    public void dispatchOverdueOrders() {
        try {
            int affected = autoDispatchService.dispatchOverdueOrders();
            if (affected > 0) {
                log.info("技师订单自动派单完成，affected={}", affected);
            }
        } catch (RuntimeException exception) {
            // 调度任务异常不能阻断后续周期，未处理订单会在下一次扫描继续重试。
            log.error("技师订单自动派单扫描失败", exception);
        }
    }
}
