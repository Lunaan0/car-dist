package com.ruoyi.server.task;

import com.ruoyi.server.service.ContractArchiveService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定时补齐待处理的签署合同 PDF 归档。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ContractArchiveTask {
    private final ContractArchiveService contractArchiveService;

    @Scheduled(fixedDelayString = "${dist.contract.archive.fixed-delay-ms:60000}")
    public void archivePendingContracts() {
        try {
            int processed = contractArchiveService.processPendingSimulationArchives(20)
                + contractArchiveService.processPendingQizongArchives(20);
            processed += contractArchiveService.processSimulationPresentationUpgrades(20);
            if (processed > 0) {
                log.info("合同归档补偿任务已处理 {} 条记录", processed);
            }
        } catch (RuntimeException exception) {
            log.error("合同归档补偿任务执行失败", exception);
        }
    }
}
