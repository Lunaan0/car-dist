package com.ruoyi.server.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.entity.domain.PaymentRefund;
import com.ruoyi.server.entity.domain.PaymentTransaction;
import com.ruoyi.server.mapper.PaymentRefundMapper;
import com.ruoyi.server.mapper.PaymentTransactionMapper;
import com.ruoyi.server.service.IUniversalPaymentService;
import com.ruoyi.server.support.MoneyReconcileSchedule;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/** 回调丢失和进程重启后的持久化补偿；每批有界，失败不阻断其他交易。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MoneyPaymentReconcileTask {
    private final MoneyGatewayProperties properties;
    private final PaymentTransactionMapper transactions;
    private final PaymentRefundMapper refunds;
    private final IUniversalPaymentService service;

    @Scheduled(fixedDelayString = "${app.money.reconcile-delay-ms:30000}")
    public void reconcile() {
        if (!properties.isPaymentReconcileEnabled()) return;
        var pending = transactions.selectList(new LambdaQueryWrapper<PaymentTransaction>()
            .isNotNull(PaymentTransaction::getChannelProfileId).ne(PaymentTransaction::getPaymentEnvironment, "mock")
            .and(w -> w.eq(PaymentTransaction::getStatus, "PENDING").or()
                .nested(p -> p.eq(PaymentTransaction::getStatus, "PAID").eq(PaymentTransaction::getBusinessSettled, false)))
            .apply(MoneyReconcileSchedule.DUE_SQL)
            .orderByAsc(PaymentTransaction::getLastQueryTime).orderByAsc(PaymentTransaction::getId).last("LIMIT 30"));
        for (PaymentTransaction transaction : pending) {
            // 候选列表可能被多个实例同时读取；只有更新原查询时间成功的实例继续处理。
            var claim=new LambdaUpdateWrapper<PaymentTransaction>().eq(PaymentTransaction::getId,transaction.getId())
                .eq(PaymentTransaction::getStatus,transaction.getStatus()).apply(MoneyReconcileSchedule.DUE_SQL)
                .set(PaymentTransaction::getLastQueryTime,LocalDateTime.now());
            if(transaction.getLastQueryTime()==null) claim.isNull(PaymentTransaction::getLastQueryTime);
            else claim.eq(PaymentTransaction::getLastQueryTime,transaction.getLastQueryTime());
            try {
                if(transactions.update(null,claim)!=1) continue;
                service.reconcilePayment(transaction.getTradeNo());
            }
            catch (RuntimeException ex) { log.warn("资金交易补偿待重试: id={}, errorType={}", transaction.getId(), ex.getClass().getSimpleName()); }
        }
        var processing = refunds.selectList(new LambdaQueryWrapper<PaymentRefund>()
            .in(PaymentRefund::getStatus, "PROCESSING", "SUCCESS")
            .exists("SELECT 1 FROM payment_transaction t WHERE t.id = payment_refund.transaction_id "
                + "AND t.status = 'REFUNDING' AND t.channel_profile_id IS NOT NULL AND t.payment_environment <> 'mock'")
            .apply(MoneyReconcileSchedule.DUE_SQL)
            .orderByAsc(PaymentRefund::getLastQueryTime).orderByAsc(PaymentRefund::getId).last("LIMIT 20"));
        for (PaymentRefund refund : processing) {
            var claim=new LambdaUpdateWrapper<PaymentRefund>().eq(PaymentRefund::getId,refund.getId())
                .eq(PaymentRefund::getStatus,refund.getStatus()).apply(MoneyReconcileSchedule.DUE_SQL)
                .set(PaymentRefund::getLastQueryTime,LocalDateTime.now());
            if(refund.getLastQueryTime()==null) claim.isNull(PaymentRefund::getLastQueryTime);
            else claim.eq(PaymentRefund::getLastQueryTime,refund.getLastQueryTime());
            try {
                if(refunds.update(null,claim)!=1) continue;
                service.reconcileRefund(refund.getId());
            }
            catch (RuntimeException ex) { log.warn("资金退款补偿待重试: id={}, errorType={}", refund.getId(), ex.getClass().getSimpleName()); }
        }
    }
}
