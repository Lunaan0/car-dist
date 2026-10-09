package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** 收款行锁串行化退款与出款来源占用；外部调用只能在本事务提交后执行。 */
@Service
@RequiredArgsConstructor
public class MoneyRefundPayoutInterlockService {
    private final PaymentTransactionMapper payments;
    private final PayoutPaymentSourceMapper sources;
    private final PayoutTransactionMapper payouts;

    public void reserve(PayoutTransaction payout, Collection<Long> paymentIds) {
        requireTransaction();
        if (payout == null || payout.getId() == null || paymentIds == null || paymentIds.isEmpty()
            || paymentIds.stream().anyMatch(id -> id == null || id <= 0)) throw new ServiceException("出款缺少有效收款来源关联");
        // 未知配置不能归入测试环境；来源互锁也独立执行环境校验。
        String environment = String.valueOf(payout.getPaymentEnvironment());
        boolean production = Set.of("alipay_prod", "wechat_prod").contains(environment);
        if (!production && !Set.of("mock", "alipay_sandbox").contains(environment)) {
            throw new ServiceException("出款环境无效，不能占用收款来源");
        }
        var expectedIds = new TreeSet<>(paymentIds);
        var lockedPayments = new ArrayList<PaymentTransaction>();
        for (Long paymentId : expectedIds) {
            PaymentTransaction payment = payments.selectOne(new LambdaQueryWrapper<PaymentTransaction>()
                .eq(PaymentTransaction::getId, paymentId).last("FOR UPDATE"));
            boolean sourceMatches = payment != null && (production
                ? Set.of("alipay_prod", "wechat_prod").contains(String.valueOf(payment.getPaymentEnvironment()))
                : Set.of("mock", "alipay_sandbox").contains(String.valueOf(payment.getPaymentEnvironment())));
            if (!sourceMatches || !paymentId.equals(payment.getId()) || !"PAID".equals(payment.getStatus()) || payment.getAmountCents() == null
                || payment.getAmountCents() <= 0 || payment.getPaidTime() == null) {
                throw new ServiceException("收款正在退款或来源环境变化，不能提交出款");
            }
            lockedPayments.add(payment);
        }
        var existing = sources.selectList(new LambdaQueryWrapper<PayoutPaymentSource>()
            .eq(PayoutPaymentSource::getPayoutId, payout.getId()).last("FOR UPDATE"));
        if (!existing.isEmpty()) {
            var stored = existing.stream().map(PayoutPaymentSource::getPaymentTransactionId).collect(Collectors.toSet());
            if (!stored.equals(expectedIds) || existing.stream().anyMatch(s -> !"RESERVED".equals(s.getClaimStatus()))) {
                throw new ServiceException("原出款来源关联已变化，请核查原单");
            }
            return;
        }
        if (payout.getFirstAttemptAt() != null) throw new ServiceException("历史出款尝试缺少来源关联，需先复核补齐");
        LocalDateTime now = LocalDateTime.now();
        for (Long paymentId : expectedIds) {
            PayoutPaymentSource source = new PayoutPaymentSource(); source.setPayoutId(payout.getId());
            source.setPaymentTransactionId(paymentId); source.setClaimStatus("RESERVED"); source.setCreateTime(now); source.setUpdateTime(now);
            if (sources.insert(source) != 1) throw new ServiceException("出款来源关联保存失败");
        }
    }

    /** 调用方已通过 PAID→REFUNDING CAS 持有收款行锁；锁后查关联才看得到刚提交的出款尝试。 */
    public void assertRefundAllowed(Long paymentId) {
        requireTransaction();
        if (paymentId == null || paymentId <= 0) throw new ServiceException("退款收款来源无效");
        var blocked = sources.selectList(new LambdaQueryWrapper<PayoutPaymentSource>()
            .eq(PayoutPaymentSource::getPaymentTransactionId, paymentId)
            .ne(PayoutPaymentSource::getClaimStatus, "RELEASED").last("LIMIT 1 FOR UPDATE"));
        if (!blocked.isEmpty()) throw new ServiceException("该收款已关联提交中的出款或已出款，请先查单撤销或完成财务追偿后再退款");
        // 升级前已尝试、未补关联的流水无法证明不相关，须先复核；不将缺记录解释为无资金占用。
        var legacy = payouts.selectList(new LambdaQueryWrapper<PayoutTransaction>()
            .isNotNull(PayoutTransaction::getFirstAttemptAt)
            .notExists("SELECT 1 FROM payout_payment_source s WHERE s.payout_id = payout_transaction.id")
            .last("LIMIT 1 FOR UPDATE"));
        if (!legacy.isEmpty()) throw new ServiceException("历史出款缺少资金来源关联，需完成复核后恢复退款");
    }

    /** 与提现核销同一事务；渠道失败但余额未解冻时仍不能退款。 */
    public void settle(PayoutTransaction payout) {
        requireTransaction();
        if (payout == null || payout.getId() == null) throw new ServiceException("出款来源核销参数无效");
        String target = "SUCCESS".equals(payout.getStatus()) ? "SPENT"
            : Set.of("FAILED", "CLOSED").contains(String.valueOf(payout.getStatus())) ? "RELEASED" : null;
        if (target == null) throw new ServiceException("出款未达到可处理资金来源的终态");
        var existing = sources.selectList(new LambdaQueryWrapper<PayoutPaymentSource>()
            .eq(PayoutPaymentSource::getPayoutId, payout.getId()).last("FOR UPDATE"));
        if (existing.isEmpty() && payout.getFirstAttemptAt() != null) throw new ServiceException("已尝试出款缺少来源关联，保留渠道事实待复核");
        if (existing.stream().anyMatch(s -> !"RESERVED".equals(s.getClaimStatus()) && !target.equals(s.getClaimStatus()))) {
            throw new ServiceException("出款来源占用状态与渠道终态不一致");
        }
        long reserved = existing.stream().filter(s -> "RESERVED".equals(s.getClaimStatus())).count();
        if (reserved == 0) return;
        int changed = sources.update(null, new LambdaUpdateWrapper<PayoutPaymentSource>()
            .eq(PayoutPaymentSource::getPayoutId, payout.getId()).eq(PayoutPaymentSource::getClaimStatus, "RESERVED")
            .set(PayoutPaymentSource::getClaimStatus, target).set(PayoutPaymentSource::getUpdateTime, LocalDateTime.now()));
        if (changed != reserved) throw new ServiceException("出款来源核销竞争，请保留冻结后重试");
    }

    private void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("退款出款互锁必须加入资金事务");
    }
}
