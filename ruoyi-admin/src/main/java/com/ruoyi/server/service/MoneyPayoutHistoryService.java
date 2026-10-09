package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.entity.vo.*;
import com.ruoyi.server.mapper.PayoutTransactionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;

/** 四端历史分页批量读取出款事实，防止旧申请状态把模拟结果显示成真实到账。 */
@Service
@RequiredArgsConstructor
public class MoneyPayoutHistoryService {
    private final PayoutTransactionMapper payouts;

    public void enrich(List<DistFinanceWithdrawal> source, List<?> views) {
        Map<Long, DistFinanceWithdrawal> byId = new HashMap<>();
        for (var withdrawal : source) {
            if (withdrawal != null && withdrawal.getId() != null
                && Set.of("alipay_transfer", "wechat_transfer").contains(String.valueOf(withdrawal.getPayoutChannel()))) {
                byId.put(withdrawal.getId(), withdrawal);
            }
        }
        if (byId.isEmpty()) return;
        Map<Long, PayoutTransaction> facts = new HashMap<>();
        for (var payout : payouts.selectList(new LambdaQueryWrapper<PayoutTransaction>()
            .in(PayoutTransaction::getWithdrawalId, byId.keySet()))) {
            var withdrawal = byId.get(payout.getWithdrawalId());
            String expectedProvider = withdrawal == null ? null : "wechat_transfer".equals(withdrawal.getPayoutChannel()) ? "WECHAT" : "ALIPAY";
            if (withdrawal == null || !Objects.equals(withdrawal.getApplicantUserId(), payout.getApplicantUserId())
                || !Objects.equals(withdrawal.getApplyAmountCents(), payout.getAmountCents())
                || !Objects.equals(expectedProvider, payout.getProvider()) || payout.getStatus() == null
                || facts.putIfAbsent(payout.getWithdrawalId(), payout) != null) throw new ServiceException("提现历史与出款事实不一致，请核查");
        }
        // 只复制公开状态与环境；账户密文、商户配置和确认参数不进入历史列表。
        for (Object view : views) {
            if (view instanceof FinanceWithdrawalVO value) {
                var payout = facts.get(value.getId()); if (payout == null) continue;
                value.setPayoutEnvironment(payout.getPaymentEnvironment()); value.setPayoutStatus(status(payout));
                value.setPayoutBusinessSettled(Boolean.TRUE.equals(payout.getBusinessSettled())); value.setOnlinePayout(true);
            } else if (view instanceof AppReferralWithdrawalVO value) {
                var payout = facts.get(value.getId()); if (payout == null) continue;
                value.setPayoutEnvironment(payout.getPaymentEnvironment()); value.setPayoutStatus(status(payout));
                value.setPayoutBusinessSettled(Boolean.TRUE.equals(payout.getBusinessSettled()));
                value.setNextAction("mock".equals(payout.getPaymentEnvironment()) ? "mock_wait" : "refresh_payout_status");
            } else if (view instanceof MonthlyDividendWithdrawalRecordVO value) {
                var payout = facts.get(value.getId()); if (payout == null) continue;
                value.setPayoutEnvironment(payout.getPaymentEnvironment()); value.setPayoutStatus(status(payout));
                value.setPayoutBusinessSettled(Boolean.TRUE.equals(payout.getBusinessSettled()));
                value.setNextAction("mock".equals(payout.getPaymentEnvironment()) ? "mock_wait" : "refresh_payout_status");
            } else throw new IllegalArgumentException("不支持的提现历史视图");
        }
    }
    private String status(PayoutTransaction payout) { return payout.getStatus().toLowerCase(Locale.ROOT); }
}
