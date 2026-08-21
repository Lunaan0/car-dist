package com.ruoyi.backend.task;

import com.ruoyi.backend.service.ContractArchiveService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定时补齐历史本地模拟合同的私有 PDF 归档。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ContractArchiveTask {
    private final ContractArchiveService contractArchiveService;

    @Scheduled(fixedDelayString = "${dist.contract.archive.fixed-delay-ms:60000}")
    public void archiveSimulationContracts() {
        try {
            int processed = contractArchiveService.processPendingSimulationArchives(20);
            processed += contractArchiveService.processSimulationPresentationUpgrades(Math.max(0, 20 - processed));
            if (processed > 0) {
                log.info("合同模拟归档任务已处理 {} 条记录", processed);
            }
        } catch (RuntimeException exception) {
            log.error("合同模拟归档任务执行失败", exception);
        }
    }
}
