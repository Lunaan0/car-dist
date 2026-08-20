package com.ruoyi.agent.task;

import com.ruoyi.agent.service.IHumanCustomerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定期关闭已接入后长期空闲的人工客服会话。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HumanCustomerSessionExpiryTask {

    private final IHumanCustomerService humanCustomerService;

    /** 每 30 秒巡检一次；该任务仅更新状态和刷新超时开放列表，不能删除历史咨询记录。 */
    @Scheduled(fixedDelay = 30000L)
    public void expireIdleSessions() {
        try {
            humanCustomerService.expireIdleSessions();
            humanCustomerService.notifyExpiredAssignedSessions();
        } catch (RuntimeException exception) {
            // 定时任务失败不能影响正常实时沟通，下一次巡检会再次处理尚未关闭的会话。
            log.warn("人工客服会话超时巡检失败", exception);
        }
    }
}
