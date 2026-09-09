package com.ruoyi.backend.task;

import com.ruoyi.backend.service.IDistFinanceCenterService;
import com.ruoyi.backend.service.ReferralIncomeProjectionService;
import com.ruoyi.backend.service.StoreReferralService;
import com.ruoyi.backend.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.backend.enums.WithdrawalPayoutStatus;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 收益事实补偿任务。
 *
 * <p>新车尾款、交付与推荐收益已经由 Outbox 按订单定点处理。本任务兼容尚未完成事件化改造的
 * 配件、充电、维保、救援和保险来源，并限量补齐历史荐店事实；不能重新加入新车订单扫描，
 * 也不能由查询接口触发。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DistFinanceReconciliationTask {

    private final IDistFinanceCenterService financeCenterService;
    private final ReferralIncomeProjectionService referralIncomeProjectionService;
    private final StoreReferralService storeReferralService;
    private final DistFinanceWithdrawalMapper withdrawalMapper;

    @Scheduled(cron = "${dist.finance.reconciliation.cron:0 15 * * * ?}")
    public void reconcileMissingLedgers() {
        try {
            financeCenterService.syncBusinessLedgers();
            int repairedStoreReferrals = storeReferralService.reconcileMissingReferrals(100);
            if (repairedStoreReferrals > 0) {
                log.info("历史荐店事实补偿完成，repaired={}", repairedStoreReferrals);
            }
            referralIncomeProjectionService.rebuildAll();
        } catch (Exception exception) {
            log.error("收益台账补偿对账失败", exception);
        }
    }

    /**
     * 微信转账只由服务端查询或验签回调推进。原生 App 回前台刷新只是一次额外查询，
     * 该补偿任务负责应用未回前台、网络失败和确认超时三种情形。
     */
    @Scheduled(fixedDelayString = "${app.finance.wechat-transfer.reconcile-fixed-delay-ms:60000}")
    public void reconcileWechatWithdrawals() {
        for (DistFinanceWithdrawal withdrawal : withdrawalMapper.selectWechatTransfersForReconcile(100)) {
            try {
                if (WithdrawalPayoutStatus.WAITING_USER_CONFIRM.getValue().equals(withdrawal.getPayoutStatus())
                    && withdrawal.getPayoutExpiresAt() != null && withdrawal.getPayoutExpiresAt().isBefore(LocalDateTime.now())) {
                    financeCenterService.closeWechatTransfer(withdrawal.getId(), "用户确认收款超时");
                } else {
                    financeCenterService.queryWechatTransfer(withdrawal.getId());
                }
            } catch (Exception exception) {
                log.warn("微信提现补偿查询失败，withdrawalId={}", withdrawal.getId(), exception);
            }
        }
    }
}
