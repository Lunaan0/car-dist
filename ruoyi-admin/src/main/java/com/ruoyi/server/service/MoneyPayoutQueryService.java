package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.PayoutTransaction;
import com.ruoyi.server.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.server.mapper.PayoutTransactionMapper;
import com.ruoyi.server.provider.money.ChannelUncertainException;
import com.ruoyi.server.provider.money.MoneyChannelRouter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.Objects;

/** 四端查询本人出款；确认包只在待确认状态返回，不以客户端结果确认到账。 */
@Service
@RequiredArgsConstructor
public class MoneyPayoutQueryService {
    private final PayoutTransactionMapper payouts;
    private final DistFinanceWithdrawalMapper withdrawals;
    private final MoneyPayoutReconcileService reconciliation;
    private final MoneyChannelRouter router;
    private final PayoutAccountCrypto crypto;

    public Action view(Long userId, Long withdrawalId) {
        PayoutTransaction payout = own(userId, withdrawalId);
        String confirmation = null;
        if ("WAITING_USER_CONFIRM".equals(payout.getStatus()) && !Boolean.TRUE.equals(payout.getCancelRequested())
            && !"mock".equals(payout.getPaymentEnvironment())
            && "WECHAT".equals(payout.getProvider()) && payout.getConfirmationCiphertext() != null) {
            router.requireSnapshot(payout);
            confirmation = crypto.decrypt(payout.getConfirmationCiphertext(), MoneyPayoutExecutionService.context(payout, "confirmation"));
        }
        return new Action(withdrawalId, payout.getId(), payout.getProvider().toLowerCase(java.util.Locale.ROOT), payout.getPaymentEnvironment(),
            payout.getStatus().toLowerCase(java.util.Locale.ROOT), payout.getAmountCents(), Boolean.TRUE.equals(payout.getBusinessSettled()),
            "mock".equals(payout.getPaymentEnvironment()) ? "mock_wait" : confirmation == null ? "refresh" : "confirm_wechat_receipt",
            payout.getMerchantIdSnapshot(), payout.getAppIdSnapshot(), confirmation, payout.getExpiresAt(),
            "mock".equals(payout.getPaymentEnvironment()) ? "模拟出款仅用于测试，不会真实到账；由测试后台推进结果"
                : payout.getChannelLastError() == null ? null : "出款结果待核查，请查看状态或联系财务");
    }

    public Action refresh(Long userId, Long withdrawalId) {
        PayoutTransaction payout = own(userId, withdrawalId);
        if (!"NOT_STARTED".equals(payout.getStatus()) && !Boolean.TRUE.equals(payout.getBusinessSettled())
            && (payout.getLastQueryTime() == null || payout.getLastQueryTime().isBefore(LocalDateTime.now().minusSeconds(3)))) {
            try { reconciliation.reconcile(payout.getId()); }
            catch (ChannelUncertainException unknown) { /* 返回持久化状态，不把网络不确定解释为到账或失败。 */ }
        }
        return view(userId, withdrawalId);
    }

    private PayoutTransaction own(Long userId, Long withdrawalId) {
        var withdrawal = withdrawalId == null ? null : withdrawals.selectById(withdrawalId);
        if (userId == null || withdrawal == null || !userId.equals(withdrawal.getApplicantUserId())) throw new ServiceException("无权访问该提现申请");
        var payout = payouts.selectOne(new LambdaQueryWrapper<PayoutTransaction>().eq(PayoutTransaction::getWithdrawalId, withdrawalId));
        if (payout == null || !Objects.equals(payout.getApplicantUserId(), userId)
            || !Objects.equals(payout.getAmountCents(), withdrawal.getApplyAmountCents())) throw new ServiceException("在线出款流水不存在或不一致");
        return payout;
    }

    public record Action(Long withdrawalId, Long payoutId, String provider, String environment, String status,
                         Long amountCents, boolean businessSettled, String nextAction, String merchantId, String appId,
                         String confirmationInfo, LocalDateTime expiresAt, String message) {
        @Override public String toString() { return "PayoutAction[payoutId=" + payoutId + ", status=" + status + "]"; }
    }
}
