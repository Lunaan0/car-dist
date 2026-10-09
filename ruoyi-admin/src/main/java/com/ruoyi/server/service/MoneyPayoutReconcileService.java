package com.ruoyi.server.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 外部执行与本地核销使用独立提交边界，核销失败不抹去已记录的渠道终态。 */
@Service
@RequiredArgsConstructor
public class MoneyPayoutReconcileService {
    private final MoneyPayoutExecutionService execution;
    private final IDistFinanceCenterService finance;

    public void reconcile(Long payoutId) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("出款补偿必须在业务事务外启动");
        RuntimeException failure = null;
        try { execution.execute(payoutId); }
        catch (RuntimeException error) { failure = error; }
        finance.settleOnlinePayout(payoutId);
        if (failure != null) throw failure;
    }
}
