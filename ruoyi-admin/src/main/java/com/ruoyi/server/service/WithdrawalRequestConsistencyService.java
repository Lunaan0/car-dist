package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.enums.WithdrawalPayoutChannel;
import com.ruoyi.server.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.List;
import java.util.Objects;
import java.util.Collection;
import java.util.HashSet;
import java.util.stream.Collectors;

/** 重放申请只读原有快照，不重新绑定账户、冻结余额或创建出款。 */
@Service
@RequiredArgsConstructor
public class WithdrawalRequestConsistencyService {
    public enum Wallet { REFERRAL, MONTHLY_DIVIDEND }
    private final DistFinanceWithdrawalMapper withdrawals;
    private final PayoutTransactionMapper payouts;
    private final DistFinanceWithdrawalItemMapper items;
    private final DistFinanceLedgerMapper ledgers;

    public DistFinanceWithdrawal requireSame(DistFinanceWithdrawal observed, Long userId, Long amount,
                                            String channelValue, Long bankCardId, Long accountId, Wallet wallet) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("提现重放必须在申请事务内校验");
        DistFinanceWithdrawal existing = observed == null || observed.getId() == null ? null
            : withdrawals.selectForPayoutUpdate(observed.getId());
        if (existing == null || userId == null || !Objects.equals(userId, existing.getApplicantUserId())
            || amount == null || amount <= 0 || !Objects.equals(amount, existing.getApplyAmountCents())) conflict();
        var channel = WithdrawalPayoutChannel.fromValue(channelValue);
        if (channel != WithdrawalPayoutChannel.fromValue(existing.getPayoutChannel())) conflict();
        if (channel == WithdrawalPayoutChannel.BANK_TRANSFER && bankCardId != null
            && !Objects.equals(bankCardId, existing.getBankCardId())) conflict();
        if (channel == WithdrawalPayoutChannel.ALIPAY_TRANSFER) {
            PayoutTransaction payout = payouts.selectByWithdrawalForUpdate(existing.getId());
            if (accountId == null || accountId <= 0 || payout == null || !"ALIPAY".equals(payout.getProvider())
                || !Objects.equals(userId, payout.getApplicantUserId())
                || !Objects.equals(amount, payout.getAmountCents())
                || !Objects.equals(accountId, payout.getAccountIdSnapshot())) conflict();
        }
        if (wallet != null) requireWallet(existing, wallet);
        return existing;
    }

    private void requireWallet(DistFinanceWithdrawal existing, Wallet wallet) {
        List<DistFinanceLedger> sources = loadSources(existing);
        if (wallet == Wallet.MONTHLY_DIVIDEND) {
            if (sources.stream().anyMatch(source -> !"monthly_dividend".equals(source.getLedgerType()))) conflict();
        } else if (sources.stream().noneMatch(source -> "referral_income".equals(source.getSourceType()))
            || sources.stream().anyMatch(source -> !"referral_income".equals(source.getSourceType())
                && !"settlement_tax".equals(source.getSourceType()))) conflict();
    }

    public void requireLedgerSet(DistFinanceWithdrawal existing, Collection<Long> requested) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("提现重放必须在申请事务内校验");
        if (requested == null || requested.isEmpty() || requested.stream().anyMatch(Objects::isNull)
            || new HashSet<>(requested).size() != requested.size()) conflict();
        var actual = loadSources(existing).stream().map(DistFinanceLedger::getId).collect(Collectors.toSet());
        if (!actual.equals(new HashSet<>(requested))) conflict();
    }

    /** 全额重放检查原钱包，不使用变化后的可提现余额重新定义原请求。 */
    public void requireCashWallet(DistFinanceWithdrawal existing, Long storeId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("提现重放必须在申请事务内校验");
        var sources = loadSources(existing);
        if (sources.stream().anyMatch(source -> !java.util.Set.of("commission", "delivery_service_fee").contains(String.valueOf(source.getLedgerType()))
            || storeId != null && !Objects.equals(storeId, source.getStoreId()))) conflict();
    }

    private List<DistFinanceLedger> loadSources(DistFinanceWithdrawal existing) {
        // 使用当前读，保证等待并发申请提交后能看见其分配；不能依赖事务开始时的旧快照。
        var allocations = items.selectList(new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
            .eq(DistFinanceWithdrawalItem::getWithdrawalId, existing.getId()).last("FOR UPDATE"));
        List<DistFinanceLedger> sources;
        if (allocations.isEmpty()) {
            sources = ledgers.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getWithdrawalId, existing.getId()).last("FOR UPDATE"));
        } else {
            var ids = allocations.stream().map(DistFinanceWithdrawalItem::getLedgerId).distinct().toList();
            if (ids.stream().anyMatch(Objects::isNull)) conflict();
            sources = ledgers.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
                .in(DistFinanceLedger::getId, ids).orderByAsc(DistFinanceLedger::getId).last("FOR UPDATE"));
            if (sources.size() != ids.size()) conflict();
        }
        if (sources.isEmpty() || sources.stream().anyMatch(source -> !Objects.equals(existing.getApplicantUserId(), source.getBeneficiaryUserId()))) conflict();
        return sources;
    }

    private void conflict() { throw new ServiceException("提现请求号已用于不同的金额、渠道、账户或钱包，请核对原申请"); }
}
