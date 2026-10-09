package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.server.entity.domain.PayoutTransaction;
import com.ruoyi.server.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.server.mapper.PayoutTransactionMapper;
import com.ruoyi.server.provider.money.*;
import com.ruoyi.server.provider.money.MoneyChannel.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

/** 在事务外执行已提交的出款指令；只写渠道事实，业务核销由独立事务重试。 */
@Service
@RequiredArgsConstructor
public class MoneyPayoutExecutionService {
    private static final Set<String> TERMINAL = Set.of("SUCCESS", "FAILED", "CLOSED");
    private static final Set<String> EXECUTABLE = Set.of("QUEUED", "SUBMITTING", "PROCESSING", "WAITING_USER_CONFIRM", "UNKNOWN", "CANCELING");
    private final PayoutTransactionMapper payouts;
    private final DistFinanceWithdrawalMapper withdrawals;
    private final MoneyChannelRouter router;
    private final PayoutAccountCrypto crypto;
    @org.springframework.beans.factory.annotation.Autowired private IDistFinanceCenterService finance;

    public PayoutResult execute(Long payoutId) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("出款渠道调用必须在事务外执行");
        PayoutTransaction payout = payouts.selectById(payoutId);
        if (payout == null) throw new ServiceException("出款流水不存在");
        if (TERMINAL.contains(payout.getStatus())) return storedResult(payout);
        if (!EXECUTABLE.contains(payout.getStatus()) || payout.getAuthorizedAt() == null
            || payout.getAuthorizedBy() == null || payout.getAuthorizedBy().isBlank()) throw new ServiceException("出款尚未由财务授权");
        DistFinanceWithdrawal withdrawal = withdrawals.selectById(payout.getWithdrawalId());
        if (withdrawal == null || !"approved".equals(withdrawal.getAuditStatus())
            || !java.util.Objects.equals(withdrawal.getApplicantUserId(), payout.getApplicantUserId())
            || !java.util.Objects.equals(withdrawal.getApplyAmountCents(), payout.getAmountCents())
            || payout.getAmountCents() == null || payout.getAmountCents() <= 0) throw new ServiceException("出款与审核申请不一致");
        MoneyChannel channel = router.channel(payout);
        String lease = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        int claimed = payouts.update(null, new LambdaUpdateWrapper<PayoutTransaction>()
            .eq(PayoutTransaction::getId, payoutId).eq(PayoutTransaction::getStatus, payout.getStatus())
            .and(w -> w.isNull(PayoutTransaction::getChannelLeaseUntil).or().le(PayoutTransaction::getChannelLeaseUntil, now))
            .set(PayoutTransaction::getChannelLeaseToken, lease).set(PayoutTransaction::getChannelLeaseUntil, now.plusSeconds(90)));
        if (claimed != 1) throw new ServiceException("出款正在处理，请稍后查询");
        try {
            PayoutOrder order = new PayoutOrder(payout.getChannelProfileId(), payout.getRequestNo(), payout.getAmountCents(),
                crypto.decrypt(payout.getRecipientAccountCiphertext(), context(payout, "account")),
                crypto.decrypt(payout.getRecipientNameCiphertext(), context(payout, "name")), "收益提现");
            PayoutResult result;
            if (payout.getFirstAttemptAt() == null) {
                if (Boolean.TRUE.equals(payout.getCancelRequested())) {
                    // 尚无一次外部尝试且持有执行租约，关闭本地指令不涉及渠道资金。
                    result = new PayoutResult(PayoutState.CLOSED, null, null, null, null);
                } else {
                    result = submit(channel, order, payoutId, lease);
                }
            } else {
                result = channel.queryTransfer(order);
                requireResult(result);
                if (result.state() == PayoutState.NOT_FOUND && !Boolean.TRUE.equals(payout.getCancelRequested())) {
                    // 查单有时间窗口；过期查无记录不构成重新提交依据。
                    if (payout.getFirstAttemptAt().isBefore(now.minusDays(29))) throw new ChannelUncertainException();
                    result = submit(channel, order, payoutId, lease);
                } else if (Boolean.TRUE.equals(payout.getCancelRequested()) && !terminal(result.state())
                    && result.state() != PayoutState.NOT_FOUND && result.state() != PayoutState.UNKNOWN) {
                    if (!"WECHAT".equals(payout.getProvider())) throw new ServiceException("该出款渠道不支持撤销");
                    result = channel.closeTransfer(order);
                } else if (result.state() == PayoutState.WAITING_USER_CONFIRM && "WECHAT".equals(payout.getProvider())
                    && !"mock".equals(payout.getPaymentEnvironment())
                    && (payout.getConfirmationCiphertext() == null || payout.getConfirmationCiphertext().isBlank())) {
                    // 首次创建回包丢失时，用完全相同的请求号和快照恢复确认参数，不生成第二张单据。
                    result = submit(channel, order, payoutId, lease);
                }
            }
            requireResult(result);
            // NOT_FOUND 保留 UNKNOWN，绝不释放冻结；错误或超时也由后续原单查询裁决。
            String state = result.state() == PayoutState.NOT_FOUND ? "UNKNOWN" : result.state().name();
            if (result.channelTransferNo() != null && payout.getChannelTransferNo() != null
                && !result.channelTransferNo().equals(payout.getChannelTransferNo())) throw new ChannelUncertainException();
            if (result.state() == PayoutState.SUCCESS && (result.channelTransferNo() == null || result.channelTransferNo().isBlank())) {
                throw new ChannelUncertainException();
            }
            LambdaUpdateWrapper<PayoutTransaction> update = owned(payoutId, lease)
                .notIn(PayoutTransaction::getStatus, TERMINAL)
                .set(PayoutTransaction::getStatus, state).set(PayoutTransaction::getLastQueryTime, LocalDateTime.now())
                .set(PayoutTransaction::getUpdateTime, LocalDateTime.now()).set(PayoutTransaction::getChannelLastError, safe(result.errorCode()));
            if (result.channelTransferNo() != null) update.set(PayoutTransaction::getChannelTransferNo, result.channelTransferNo());
            if (result.expiresAt() != null) update.set(PayoutTransaction::getExpiresAt, result.expiresAt());
            if (result.state() == PayoutState.WAITING_USER_CONFIRM) {
                if (result.confirmationInfo() != null && !result.confirmationInfo().isBlank()) {
                    update.set(PayoutTransaction::getConfirmationCiphertext, crypto.encrypt(result.confirmationInfo(), context(payout, "confirmation")));
                }
                // 查单不含确认参数，保留已保存的创建响应，不能用空值覆盖。
            } else update.set(PayoutTransaction::getConfirmationCiphertext, null);
            if (payouts.update(null, update) != 1) throw new ChannelUncertainException();
            return result;
        } catch (RuntimeException error) {
            payouts.update(null, owned(payoutId, lease).notIn(PayoutTransaction::getStatus, TERMINAL)
                .set(PayoutTransaction::getStatus, "UNKNOWN").set(PayoutTransaction::getLastQueryTime, LocalDateTime.now())
                .set(PayoutTransaction::getChannelLastError, error instanceof ChannelRejectedException rejected ? safe(rejected.getErrorCode()) : "RESULT_UNKNOWN"));
            throw error;
        } finally {
            payouts.update(null, owned(payoutId, lease).set(PayoutTransaction::getChannelLeaseToken, null)
                .set(PayoutTransaction::getChannelLeaseUntil, null));
        }
    }

    private PayoutResult storedResult(PayoutTransaction payout) {
        return new PayoutResult(PayoutState.valueOf(payout.getStatus()), payout.getChannelTransferNo(), null, payout.getExpiresAt(), payout.getChannelLastError());
    }
    private PayoutResult submit(MoneyChannel channel, PayoutOrder order, Long payoutId, String lease) {
        if (finance == null) throw new ServiceException("出款资金校验服务未配置");
        // 独立事务提交资格校验和尝试标记后才能发起外部调用，重启后仍按同一请求号查单。
        finance.recordOnlinePayoutAttempt(payoutId, lease);
        return channel.transfer(order);
    }
    private boolean terminal(PayoutState state) { return TERMINAL.contains(state.name()); }
    private void requireResult(PayoutResult result) { if (result == null || result.state() == null) throw new ChannelUncertainException(); }
    private LambdaUpdateWrapper<PayoutTransaction> owned(Long id, String lease) {
        return new LambdaUpdateWrapper<PayoutTransaction>().eq(PayoutTransaction::getId, id).eq(PayoutTransaction::getChannelLeaseToken, lease);
    }
    private String safe(String value) { return value == null ? null : value.matches("[A-Za-z0-9_.-]{1,100}") ? value : "CHANNEL_ERROR"; }
    public static String context(PayoutTransaction payout, String field) {
        return "payout|" + payout.getApplicantUserId() + "|" + payout.getRequestNo() + "|" + payout.getProvider()
            + "|" + payout.getPaymentEnvironment() + "|" + field;
    }
}
