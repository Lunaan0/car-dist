package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.config.WeChatProperties;
import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.config.MoneyGatewayProperties.Provider;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.enums.PaymentMethod;
import com.ruoyi.server.mapper.*;
import com.ruoyi.server.provider.money.MoneyChannelRouter;
import com.ruoyi.server.provider.money.MoneyConfigurationRegistry.Purpose;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

/** 申请事务内冻结收款身份与商户版本；此处不调用任何支付渠道，也不授权打款。 */
@Service
@RequiredArgsConstructor
public class MoneyPayoutPreparationService {
    private final PayoutTransactionMapper payouts;
    private final PayoutAccountService accounts;
    private final PayoutAccountCrypto crypto;
    private final DistUserMapper users;
    private final MoneyChannelRouter router;
    private final MoneyGatewayProperties properties;
    private final WeChatProperties wechat;

    public PayoutTransaction prepare(DistFinanceWithdrawal withdrawal, Provider provider, Long accountId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("出款快照必须与提现申请在同一事务内保存");
        if (!properties.isEnabled()) throw new ServiceException("在线提现渠道尚未开放");
        if (withdrawal == null || withdrawal.getId() == null || withdrawal.getApplicantUserId() == null
            || withdrawal.getApplyAmountCents() == null || withdrawal.getApplyAmountCents() <= 0
            || !"pending".equals(withdrawal.getAuditStatus()) || provider == null) throw new ServiceException("提现申请快照不完整");
        PayoutTransaction existing = payouts.selectOne(new LambdaQueryWrapper<PayoutTransaction>()
            .eq(PayoutTransaction::getWithdrawalId, withdrawal.getId()));
        if (existing != null) {
            if (!Objects.equals(existing.getApplicantUserId(), withdrawal.getApplicantUserId())
                || !Objects.equals(existing.getAmountCents(), withdrawal.getApplyAmountCents())
                || !provider.name().equals(existing.getProvider())) throw new ServiceException("提现幂等请求与原出款快照不一致");
            return existing;
        }
        var selection = router.select(provider == Provider.ALIPAY ? PaymentMethod.ALIPAY : PaymentMethod.WECHAT, Purpose.PAYOUT);
        PayoutTransaction payout = new PayoutTransaction();
        payout.setWithdrawalId(withdrawal.getId()); payout.setApplicantUserId(withdrawal.getApplicantUserId());
        payout.setRequestNo("PO" + UUID.randomUUID().toString().replace("-", "").substring(0, 28).toUpperCase(java.util.Locale.ROOT));
        payout.setProvider(provider.name()); payout.setChannelProfileId(selection.profileId());
        payout.setPaymentEnvironment(selection.environment()); payout.setMerchantIdSnapshot(selection.merchantId());
        payout.setAppIdSnapshot(selection.appId()); payout.setAmountCents(withdrawal.getApplyAmountCents());
        String accountValue;
        String realName;
        if (provider == Provider.ALIPAY) {
            var snapshot = accounts.snapshotAlipay(withdrawal.getApplicantUserId(), accountId);
            payout.setAccountIdSnapshot(snapshot.accountId()); payout.setAccountRevisionSnapshot(snapshot.revision());
            accountValue = crypto.decrypt(snapshot.accountCiphertext(), PayoutAccountService.context(snapshot.userId(),
                snapshot.provider(), snapshot.environment(), snapshot.revision(), "account"));
            realName = crypto.decrypt(snapshot.realNameCiphertext(), PayoutAccountService.context(snapshot.userId(),
                snapshot.provider(), snapshot.environment(), snapshot.revision(), "name"));
        } else {
            DistUser user = users.selectById(withdrawal.getApplicantUserId());
            String mobileAppId = wechat.getMobileApp() == null ? null : wechat.getMobileApp().getAppId();
            if (user == null || Boolean.TRUE.equals(user.getStatus()) || user.getWechatAppOpenid() == null
                || user.getWechatAppOpenid().isBlank() || user.getRealName() == null || user.getRealName().isBlank()
                || mobileAppId == null || mobileAppId.isBlank() || !mobileAppId.equals(selection.appId())) {
                throw new ServiceException("请绑定与当前移动应用一致的微信实名收款身份");
            }
            // 仅取移动应用身份，禁止回退到小程序/公众号 openid。
            accountValue = user.getWechatAppOpenid(); realName = user.getRealName().trim();
        }
        payout.setRecipientAccountCiphertext(crypto.encrypt(accountValue, MoneyPayoutExecutionService.context(payout, "account")));
        payout.setRecipientNameCiphertext(crypto.encrypt(realName, MoneyPayoutExecutionService.context(payout, "name")));
        payout.setStatus("NOT_STARTED"); payout.setCancelRequested(false); payout.setBusinessSettled(false);
        LocalDateTime now = LocalDateTime.now(); payout.setCreateTime(now); payout.setUpdateTime(now);
        if (payouts.insert(payout) != 1) throw new ServiceException("提现出款快照保存失败");
        return payout;
    }
}
