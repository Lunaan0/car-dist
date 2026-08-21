package com.ruoyi.backend.task;

import com.ruoyi.backend.service.ReferralRewardOrchestrationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 历史新车订单管理奖定点补偿任务。
 *
 * <p>在定时任务管理中按 {@code marketingManagerBonusReconciliationTask.reconcileOrder(订单IDL)}
 * 手工执行。任务不扫描全表，只针对确认漏发的订单复核已冻结的归属快照，并依赖收益业务号保证可重试。</p>
 */
@Slf4j
@Component("marketingManagerBonusReconciliationTask")
@RequiredArgsConstructor
public class MarketingManagerBonusReconciliationTask {

    private final ReferralRewardOrchestrationService referralRewardOrchestrationService;

    public void reconcileOrder(Long orderId) {
        boolean eligible = referralRewardOrchestrationService.reconcileManagerBonusForOrder(orderId);
        if (eligible) {
            log.info("历史新车订单管理奖复核完成，orderId={}", orderId);
        } else {
            log.warn("历史新车订单不满足管理奖基础门禁，未创建管理奖，orderId={}", orderId);
        }
    }
}
