package com.ruoyi.server.service;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.server.entity.vo.SalesmanWithdrawalResultVO;
import com.ruoyi.server.mapper.DistFinanceWithdrawalMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 全额申请请求号按入口分区；重放只返回原金额、状态与收款快照。 */
@Service
@RequiredArgsConstructor
public class FullWithdrawalRequestService {
    private final DistFinanceWithdrawalMapper withdrawals;
    private final WithdrawalRequestConsistencyService consistency;

    public String key(String clientRequestId, Long storeId) {
        if (clientRequestId == null || clientRequestId.isBlank()) return null; // 兼容旧客户端。
        if (!clientRequestId.matches("[A-Za-z0-9_-]{1,32}") || storeId != null && storeId <= 0) {
            throw new ServiceException("提现请求号格式无效");
        }
        return (storeId == null ? "sw:" : "st:" + storeId + ":") + clientRequestId;
    }

    public DistFinanceWithdrawal replay(Long userId, String key, String channel, Long accountId, Long storeId) {
        if (key == null) return null;
        DistFinanceWithdrawal observed = withdrawals.selectByUserAndRequestForUpdate(userId, key);
        if (observed == null) return null;
        var existing = consistency.requireSame(observed, userId, observed.getApplyAmountCents(), channel, null, accountId, null);
        consistency.requireCashWallet(existing, storeId);
        return existing;
    }

    public static SalesmanWithdrawalResultVO result(DistFinanceWithdrawal withdrawal) {
        if (withdrawal == null) throw new ServiceException("提现申请结果暂不可用，请使用原请求号重试");
        return SalesmanWithdrawalResultVO.builder().id(withdrawal.getId()).withdrawalNo(withdrawal.getWithdrawalNo())
            .applyAmountCents(withdrawal.getApplyAmountCents()).auditStatus(withdrawal.getAuditStatus())
            .payoutChannel(withdrawal.getPayoutChannel()).payoutStatus(withdrawal.getPayoutStatus()).build();
    }
}
