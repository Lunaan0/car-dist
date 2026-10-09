package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.PaymentRefund;
import com.ruoyi.server.entity.domain.PaymentTransaction;
import com.ruoyi.server.mapper.PaymentRefundMapper;
import com.ruoyi.server.mapper.PaymentTransactionMapper;
import com.ruoyi.server.provider.money.*;
import com.ruoyi.server.provider.money.MoneyChannel.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.UUID;

/** 退款流水先提交，后执行；每次重试使用同一退款号，绝不因超时重新申请一笔。 */
@Service
@RequiredArgsConstructor
public class MoneyRefundExecutionService {
    private final PaymentRefundMapper refunds;
    private final PaymentTransactionMapper transactions;
    private final MoneyChannelRouter router;
    @org.springframework.beans.factory.annotation.Autowired private com.ruoyi.server.mapper.DistOrderMapper orders;

    public RefundResult execute(Long refundId) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("退款渠道调用必须在事务外执行");
        PaymentRefund refund = refunds.selectById(refundId);
        if (refund == null) throw new ServiceException("退款流水不存在");
        if ("SUCCESS".equals(refund.getStatus())) return new RefundResult(RefundState.SUCCESS, refund.getChannelRefundNo(), null);
        if (!"PROCESSING".equals(refund.getStatus())) throw new ServiceException("退款当前不能自动执行");
        PaymentTransaction transaction = transactions.selectById(refund.getTransactionId());
        if (transaction == null || !"REFUNDING".equals(transaction.getStatus())) throw new ServiceException("原支付交易未进入退款状态");
        // 队列恢复也复核交付事实，旧请求不能绕过已交付禁止退款的规则。
        if (java.util.Set.of("CAR_ORDER","CAR_DEPOSIT","CAR_FINAL_PAYMENT").contains(transaction.getBizType())) {
            var order=orders.selectRefundDeliveryState(transaction.getBizId());
            if(order==null || order.getDeliveredTime()!=null || com.ruoyi.server.enums.CarOrderStatus.COMPLETED.equals(order.getOrderStatus()))
                throw new ServiceException("已交付购车订单不能退款，或原订单不存在");
        }
        MoneyChannel channel = router.channel(transaction);
        String lease = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        int claimed = refunds.update(null, new LambdaUpdateWrapper<PaymentRefund>()
            .eq(PaymentRefund::getId, refundId).eq(PaymentRefund::getStatus, "PROCESSING")
            .and(w -> w.isNull(PaymentRefund::getChannelLeaseUntil).or().le(PaymentRefund::getChannelLeaseUntil, now))
            .set(PaymentRefund::getChannelLeaseToken, lease).set(PaymentRefund::getChannelLeaseUntil, now.plusSeconds(90)));
        if (claimed != 1) throw new ServiceException("退款正在处理");
        try {
            RefundOrder order = new RefundOrder(transaction.getChannelProfileId(), transaction.getTradeNo(), refund.getRefundNo(),
                refund.getAmountCents(), transaction.getAmountCents(), refund.getReason());
            RefundResult result = null;
            if (refund.getLastQueryTime() != null) {
                try { result = channel.queryRefund(order); }
                catch (ChannelRejectedException ignored) { /* 按原退款号重试，绝不更换单号。 */ }
            }
            // PROCESSING/终态只继续查；UNKNOWN 使用原请求号恢复丢失的第一次申请。
            if (result == null || result.state() == RefundState.UNKNOWN) result = channel.refund(order);
            if (result == null) throw new ChannelUncertainException();
            refunds.update(null, owned(refundId, lease).set(PaymentRefund::getLastQueryTime, LocalDateTime.now())
                .set(PaymentRefund::getChannelRefundNo, result.channelRefundNo()).set(PaymentRefund::getChannelLastError, safe(result.errorCode())));
            return result;
        } catch (RuntimeException ex) {
            refunds.update(null, owned(refundId, lease).set(PaymentRefund::getLastQueryTime, LocalDateTime.now())
                .set(PaymentRefund::getChannelLastError, ex instanceof ChannelRejectedException rejected ? safe(rejected.getErrorCode()) : "RESULT_UNKNOWN"));
            throw ex;
        } finally {
            refunds.update(null, owned(refundId, lease).set(PaymentRefund::getChannelLeaseToken, null)
                .set(PaymentRefund::getChannelLeaseUntil, null));
        }
    }

    private LambdaUpdateWrapper<PaymentRefund> owned(Long id, String lease) {
        return new LambdaUpdateWrapper<PaymentRefund>().eq(PaymentRefund::getId, id).eq(PaymentRefund::getChannelLeaseToken, lease);
    }
    private String safe(String error) {
        return error == null ? null : error.matches("[A-Za-z0-9_.-]{1,100}") ? error : "CHANNEL_ERROR";
    }
}
