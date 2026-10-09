package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.PayoutTransaction;
import com.ruoyi.server.mapper.PayoutTransactionMapper;
import com.ruoyi.server.provider.money.ChannelRejectedException;
import com.ruoyi.server.provider.money.ChannelUncertainException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 财务查看出款事实，不返回收款账户密文或微信确认包。 */
@Service
@RequiredArgsConstructor
public class MoneyPayoutAdminService {
    private final PayoutTransactionMapper payouts;
    private final MoneyPayoutReconcileService reconciliation;

    public View view(Long withdrawalId) {
        PayoutTransaction payout = requirePayout(withdrawalId);
        return new View(payout.getId(), payout.getRequestNo(), payout.getProvider(), payout.getPaymentEnvironment(),
            payout.getStatus(), payout.getAmountCents(), payout.getChannelTransferNo(),
            Boolean.TRUE.equals(payout.getBusinessSettled()), payout.getChannelLastError());
    }

    public View refresh(Long withdrawalId) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("财务出款查询必须在事务外执行");
        PayoutTransaction payout = requirePayout(withdrawalId);
        if (!"NOT_STARTED".equals(payout.getStatus()) && !Boolean.TRUE.equals(payout.getBusinessSettled())) {
            // 与定时补偿相同，重试始终复用已由财务授权的原请求号，不新建打款。
            try { reconciliation.reconcile(payout.getId()); }
            catch (ChannelUncertainException | ChannelRejectedException ignored) {
                // 保留不确定状态，让财务看到最新事实；不能把渠道错误转换为本地失败并解冻。
            }
        }
        return view(withdrawalId);
    }

    private PayoutTransaction requirePayout(Long withdrawalId) {
        PayoutTransaction payout = payouts.selectOne(new LambdaQueryWrapper<PayoutTransaction>()
            .eq(PayoutTransaction::getWithdrawalId, withdrawalId));
        if (payout == null) throw new ServiceException("该申请没有在线出款流水");
        return payout;
    }

    public record View(Long payoutId, String requestNo, String provider, String environment, String status,
                       Long amountCents, String channelTransferNo, boolean businessSettled, String errorCode) {}
}
