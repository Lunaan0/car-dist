package com.ruoyi.server.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.entity.domain.PayoutTransaction;
import com.ruoyi.server.mapper.PayoutTransactionMapper;
import com.ruoyi.server.service.MoneyPayoutReconcileService;
import com.ruoyi.server.support.MoneyReconcileSchedule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.LocalDateTime;
import java.util.List;

/** 读取提交后的持久化出款指令；重启后同号恢复，终态核销失败也会继续重试。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MoneyPayoutReconcileTask {
    private final MoneyGatewayProperties properties;
    private final PayoutTransactionMapper payouts;
    private final MoneyPayoutReconcileService reconciliation;

    @Scheduled(fixedDelayString = "${app.money.payout-reconcile-delay-ms:30000}")
    public void reconcile() {
        if (!properties.isPayoutReconcileEnabled()) return;
        List<PayoutTransaction> pending = payouts.selectList(new LambdaQueryWrapper<PayoutTransaction>()
            .eq(PayoutTransaction::getBusinessSettled, false)
            .ne(PayoutTransaction::getStatus, "NOT_STARTED")
            .apply(MoneyReconcileSchedule.DUE_SQL)
            .orderByAsc(PayoutTransaction::getLastQueryTime, PayoutTransaction::getId).last("LIMIT 30"));
        for (PayoutTransaction payout : pending) {
            var claim=new LambdaUpdateWrapper<PayoutTransaction>().eq(PayoutTransaction::getId,payout.getId())
                .eq(PayoutTransaction::getStatus,payout.getStatus()).eq(PayoutTransaction::getBusinessSettled,false)
                .apply(MoneyReconcileSchedule.DUE_SQL).set(PayoutTransaction::getLastQueryTime,LocalDateTime.now());
            if(payout.getLastQueryTime()==null) claim.isNull(PayoutTransaction::getLastQueryTime);
            else claim.eq(PayoutTransaction::getLastQueryTime,payout.getLastQueryTime());
            try {
                if(payouts.update(null,claim)!=1) continue;
                reconciliation.reconcile(payout.getId());
            }
            catch (RuntimeException error) {
                // 仅记录 ID 与异常类型，禁止输出收款账号、确认包或原始渠道报文。
                log.warn("出款补偿待重试，payoutId={}, errorType={}", payout.getId(), error.getClass().getSimpleName());
            }
        }
    }
}
