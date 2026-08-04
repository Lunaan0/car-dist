package com.ruoyi.backend.task;

import com.ruoyi.backend.service.IDistFinanceCenterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 收益事实补偿任务。
 *
 * <p>正常记账应由支付、交付、保单生效等业务事件驱动。本任务只扫描并补齐历史或漏消费数据，
 * 不能由任何查询接口触发，避免“打开列表就产生收益”的读写混合问题。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DistFinanceReconciliationTask {

    private final IDistFinanceCenterService financeCenterService;

    @Scheduled(cron = "${dist.finance.reconciliation.cron:0 */5 * * * ?}")
    public void reconcileMissingLedgers() {
        try {
            financeCenterService.syncBusinessLedgers();
        } catch (Exception exception) {
            log.error("收益台账补偿对账失败", exception);
        }
    }
}
