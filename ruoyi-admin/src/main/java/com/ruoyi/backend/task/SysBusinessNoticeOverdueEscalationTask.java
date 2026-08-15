package com.ruoyi.backend.task;

import com.ruoyi.backend.service.SysBusinessNoticeBridgeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Re-notifies the responsible department manager after a backend task reaches its configured deadline.
 *
 * <p>The update is idempotent through {@code escalated_time}. The task deliberately reuses the original recipient
 * record instead of generating a second workflow event, so that a withdrawal/order/after-sale completion closes both
 * the original pending item and its manager reminder together.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SysBusinessNoticeOverdueEscalationTask {

    private final SysBusinessNoticeBridgeService businessNoticeBridgeService;

    @Scheduled(cron = "${dist.business-notice.overdue-escalation.cron:0 0 * * * ?}",
        zone = "${dist.business-notice.overdue-escalation.time-zone:Asia/Shanghai}")
    public void escalateOverdueTasks() {
        try {
            int affected = businessNoticeBridgeService.escalateOverdueManagerRecipients();
            if (affected > 0) {
                log.info("Escalated {} overdue backend business notification recipients", affected);
            }
        } catch (Exception exception) {
            // The next scheduled execution can retry; a notification escalation must never stop scheduler threads.
            log.error("Failed to escalate overdue backend business notifications", exception);
        }
    }
}
