package com.ruoyi.server.service;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.PaymentTransaction;
import com.ruoyi.server.mapper.PaymentTransactionMapper;
import com.ruoyi.server.provider.money.*;
import com.ruoyi.server.provider.money.MoneyChannel.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * 外部收款执行层。只处理已提交流水，不推进业务订单；可信渠道结果交由结算事务处理。
 * 租约用于抑制并发调用，最终幂等保证仍是持久化的 tradeNo，进程崩溃后不能换单号。
 */
@Service
@RequiredArgsConstructor
public class MoneyPaymentExecutionService {
    private final PaymentTransactionMapper transactions;
    private final MoneyChannelRouter router;

    public PaymentLaunch create(Long transactionId, Long payerUserId) {
        outsideTransaction();
        PaymentTransaction transaction = require(transactionId);
        if (payerUserId == null || !payerUserId.equals(transaction.getPayerUserId())) throw new ServiceException("无权支付该交易");
        router.requireSnapshot(transaction);
        if (!"PENDING".equals(transaction.getStatus())) throw new ServiceException("该交易已不处于待支付状态");
        if (transaction.getExpiresAt() == null || !transaction.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new ServiceException("支付参数已过期，请刷新支付状态");
        }
        if (transaction.getChannelLaunchPayload() != null) return launch(transaction.getChannelLaunchPayload());
        String lease = acquire(transaction);
        try {
            PaymentLaunch result = router.channel(transaction).createPayment(order(transaction));
            if (result == null || result.provider() == null || result.orderInfo() == null) throw new ChannelUncertainException();
            JSONObject stored = new JSONObject();
            stored.put("provider", result.provider());
            stored.put("orderInfo", result.orderInfo());
            if (transactions.update(null, leaseUpdate(transactionId, lease)
                .eq(PaymentTransaction::getStatus, "PENDING")
                .set(PaymentTransaction::getChannelLaunchPayload, stored.toJSONString())
                .set(PaymentTransaction::getChannelLastError, null)) != 1) throw new ChannelUncertainException();
            return result;
        } catch (ChannelRejectedException ex) {
            noteFailure(transactionId, lease, ex.getErrorCode());
            throw ex;
        } catch (RuntimeException ex) {
            noteFailure(transactionId, lease, "RESULT_UNKNOWN");
            throw ex;
        } finally { release(transactionId, lease); }
    }

    /** 查询事实不直接改变订单，避免通知和查单各自实现不同的结算规则。 */
    public PaymentResult query(Long transactionId) {
        outsideTransaction();
        PaymentTransaction transaction = require(transactionId);
        String lease=acquire(transaction,false);
        try {return queryOwned(transaction,lease);}
        finally {release(transactionId,lease);}
    }

    /** 关单已持有同一租约，内部查单复用它，避免重复认领导致自锁。 */
    private PaymentResult queryOwned(PaymentTransaction transaction,String lease) {
        PaymentResult result = router.channel(transaction).queryPayment(order(transaction));
        if (result == null || !Objects.equals(result.tradeNo(), transaction.getTradeNo())) throw new ChannelUncertainException();
        if (result.state() == PaymentState.PAID && (result.amountCents() != transaction.getAmountCents()
            || result.channelTradeNo() == null || result.channelTradeNo().isBlank())) throw new ChannelUncertainException();
        transactions.update(null, leaseUpdate(transaction.getId(),lease)
            .set(PaymentTransaction::getLastQueryTime, LocalDateTime.now()));
        return result;
    }

    /** 返回 PAID 时调用方必须结算；只有 CLOSED 才能释放业务单据的待支付唯一键。 */
    public PaymentResult close(Long transactionId) {
        outsideTransaction();
        PaymentTransaction transaction = require(transactionId);
        String lease = acquire(transaction);
        try {
            PaymentResult before = queryOwned(transaction,lease);
            if (before.state() == PaymentState.PAID || before.state() == PaymentState.CLOSED) return before;
            if (before.state() == PaymentState.UNKNOWN) throw new ChannelUncertainException();
            // NOT_FOUND 不等于关单，尤其是支付宝已下发但尚未消费的 App 订单串。
            router.channel(transaction).closePayment(order(transaction));
            PaymentResult after = queryOwned(transaction,lease);
            if (after.state() != PaymentState.CLOSED && after.state() != PaymentState.PAID) throw new ChannelUncertainException();
            return after;
        } finally { release(transactionId, lease); }
    }

    private PaymentOrder order(PaymentTransaction transaction) {
        return new PaymentOrder(transaction.getChannelProfileId(), transaction.getTradeNo(), transaction.getAmountCents(),
            "订单 " + transaction.getBizNo(), transaction.getExpiresAt());
    }

    private PaymentTransaction require(Long id) {
        PaymentTransaction transaction = transactions.selectById(id);
        if (transaction == null || transaction.getChannelProfileId() == null) throw new ServiceException("资金交易不存在或缺少渠道配置快照");
        return transaction;
    }

    private String acquire(PaymentTransaction transaction) {
        return acquire(transaction,true);
    }

    private String acquire(PaymentTransaction transaction,boolean pendingOnly) {
        String token = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        var claim = new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, transaction.getId())
            .and(query -> query.isNull(PaymentTransaction::getChannelLeaseUntil).or().le(PaymentTransaction::getChannelLeaseUntil, now))
            .set(PaymentTransaction::getChannelLeaseToken, token)
            .set(PaymentTransaction::getChannelLeaseUntil, now.plusSeconds(60));
        if(pendingOnly) claim.eq(PaymentTransaction::getStatus,"PENDING");
        else claim.in(PaymentTransaction::getStatus,"PENDING","CLOSED");
        int changed = transactions.update(null,claim);
        if (changed != 1) throw new ServiceException("支付请求正在处理，请稍后刷新");
        return token;
    }

    private LambdaUpdateWrapper<PaymentTransaction> leaseUpdate(Long id, String token) {
        return new LambdaUpdateWrapper<PaymentTransaction>().eq(PaymentTransaction::getId, id)
            .eq(PaymentTransaction::getChannelLeaseToken, token);
    }
    private void release(Long id, String token) {
        transactions.update(null, leaseUpdate(id, token).set(PaymentTransaction::getChannelLeaseToken, null)
            .set(PaymentTransaction::getChannelLeaseUntil, null));
    }
    private void noteFailure(Long id, String token, String code) {
        String safe = code != null && code.matches("[A-Za-z0-9_.-]{1,100}") ? code : "RESULT_UNKNOWN";
        transactions.update(null, leaseUpdate(id, token).set(PaymentTransaction::getChannelLastError, safe));
    }
    private PaymentLaunch launch(String payload) {
        try {
            JSONObject result = JSON.parseObject(payload);
            if (result == null || result.getString("provider") == null || result.get("orderInfo") == null) throw new ChannelUncertainException();
            return new PaymentLaunch(result.getString("provider"), result.get("orderInfo"));
        } catch (RuntimeException ex) { throw new ChannelUncertainException(); }
    }
    private void outsideTransaction() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("外部资金请求必须在业务事务提交后执行");
        }
    }
}
