package com.ruoyi.backend.task;

import com.ruoyi.backend.service.IDistFinanceCenterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** 结算周期任务只汇总 available 台账，不负责生成收益或重算佣金。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DistSettlementCycleTask {

    private final IDistFinanceCenterService financeCenterService;

    @Scheduled(cron = "${dist.finance.settlement.cron:0 10 1 * * ?}")
    public void createDueSettlements() {
        try {
            int count = financeCenterService.createScheduledSettlements(LocalDate.now());
            if (count > 0) {
                log.info("Generated {} finance settlements from available ledgers", count);
            }
        } catch (Exception exception) {
            log.error("Settlement cycle aggregation failed", exception);
        }
    }
}
