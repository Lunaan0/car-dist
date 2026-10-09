package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.config.MoneyGatewayProperties.Provider;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.mapper.*;
import com.ruoyi.server.provider.money.MoneyChannel.*;
import com.ruoyi.server.provider.money.MoneyConfigurationRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.time.LocalDateTime;
import java.util.*;

/** 模拟独立渠道的持久化事实。核销仍由正常执行/补偿服务完成，不在这里改余额。 */
@Service
@RequiredArgsConstructor
public class MockPayoutService {
    private static final Set<PayoutState> FINAL = Set.of(PayoutState.SUCCESS, PayoutState.FAILED, PayoutState.CLOSED);
    private final MockPayoutFactMapper facts;
    private final PayoutTransactionMapper payouts;
    private final DistFinanceWithdrawalMapper withdrawals;
    private final MoneyConfigurationRegistry registry;
    private final PayoutAccountCrypto crypto;
    private final ObjectMapper json;

    // 独立提交模拟渠道事实，模拟“渠道已受理但本地写入失败”时不会随业务事务回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public PayoutResult transfer(Provider provider, PayoutOrder order) {
        var profile = require(provider, order);
        MockPayoutFact candidate = new MockPayoutFact();
        candidate.setChannelProfileId(order.profileId()); candidate.setRequestNo(order.requestNo());
        candidate.setProvider(provider.name()); candidate.setMerchantIdSnapshot(profile.getMerchantId());
        candidate.setAppIdSnapshot(profile.getAppId()); candidate.setAmountCents(order.amountCents());
        candidate.setRequestCiphertext(crypto.encrypt(canonical(provider, order), context(provider, order)));
        candidate.setStatus(provider == Provider.WECHAT ? "WAITING_USER_CONFIRM" : "PROCESSING");
        candidate.setChannelTransferNo("MOCK_" + UUID.randomUUID().toString().replace("-", ""));
        candidate.setUpdatedBy("mock-channel"); candidate.setCreateTime(LocalDateTime.now()); candidate.setUpdateTime(candidate.getCreateTime());
        facts.insertIfAbsent(candidate);
        return checkedResult(provider, order, facts.lock(order.profileId(), order.requestNo()));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public PayoutResult query(Provider provider, PayoutOrder order) {
        require(provider, order);
        MockPayoutFact fact = facts.lock(order.profileId(), order.requestNo());
        return fact == null ? new PayoutResult(PayoutState.NOT_FOUND, null, null, null, null) : checkedResult(provider, order, fact);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public PayoutResult close(Provider provider, PayoutOrder order) {
        require(provider, order);
        if (provider != Provider.WECHAT) throw new ServiceException("该模拟渠道不支持撤销");
        MockPayoutFact fact = facts.lock(order.profileId(), order.requestNo());
        if (fact == null) return new PayoutResult(PayoutState.NOT_FOUND, null, null, null, null);
        PayoutResult current = checkedResult(provider, order, fact);
        if (FINAL.contains(current.state())) return current;
        save(fact, PayoutState.CLOSED, "mock-channel");
        return result(fact);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void simulate(Long withdrawalId, PayoutState target, String actor) {
        if (withdrawalId == null || target == null || target == PayoutState.NOT_FOUND
            || actor == null || actor.isBlank() || actor.length() > 64) throw new ServiceException("模拟结果参数无效");
        PayoutTransaction payout = payouts.selectOne(new LambdaQueryWrapper<PayoutTransaction>()
            .eq(PayoutTransaction::getWithdrawalId, withdrawalId));
        if (payout == null || !"mock".equals(payout.getPaymentEnvironment())) throw new ServiceException("仅能模拟独立 Mock 出款");
        Provider provider;
        try { provider = Provider.valueOf(payout.getProvider()); }
        catch (RuntimeException error) { throw new ServiceException("模拟出款渠道无效"); }
        var profile = registry.requireMockPayout(payout.getChannelProfileId(), provider);
        if (!Objects.equals(profile.getMerchantId(), payout.getMerchantIdSnapshot())
            || !Objects.equals(profile.getAppId(), payout.getAppIdSnapshot())) throw new ServiceException("模拟商户快照不一致");
        var withdrawal = withdrawals.selectById(withdrawalId);
        if (withdrawal == null || !"approved".equals(withdrawal.getAuditStatus())
            || !Objects.equals(withdrawal.getApplicantUserId(), payout.getApplicantUserId())
            || !Objects.equals(withdrawal.getApplyAmountCents(), payout.getAmountCents())
            || payout.getFirstAttemptAt() == null || payout.getAuthorizedAt() == null
            || payout.getAuthorizedBy() == null || payout.getAuthorizedBy().isBlank()
            || Boolean.TRUE.equals(payout.getBusinessSettled())) throw new ServiceException("须先审核并由财务发起模拟出款");
        if (target == PayoutState.WAITING_USER_CONFIRM && provider != Provider.WECHAT) throw new ServiceException("支付宝模拟出款没有微信确认状态");
        PayoutOrder order = new PayoutOrder(payout.getChannelProfileId(), payout.getRequestNo(), payout.getAmountCents(),
            crypto.decrypt(payout.getRecipientAccountCiphertext(), MoneyPayoutExecutionService.context(payout, "account")),
            crypto.decrypt(payout.getRecipientNameCiphertext(), MoneyPayoutExecutionService.context(payout, "name")), "收益提现");
        require(provider, order);
        MockPayoutFact fact = facts.lock(order.profileId(), order.requestNo());
        if (fact == null) throw new ServiceException("模拟渠道尚未受理，请先查询恢复");
        PayoutResult current = checkedResult(provider, order, fact);
        if (FINAL.contains(current.state())) {
            if (current.state() == target) return;
            throw new ServiceException("模拟出款终态不能改写");
        }
        save(fact, target, actor);
    }

    private com.ruoyi.server.config.MoneyGatewayProperties.MerchantProfile require(Provider provider, PayoutOrder order) {
        if (provider == null || order == null || order.profileId() == null || !order.profileId().matches("[A-Za-z0-9_-]{1,64}")
            || order.requestNo() == null || !order.requestNo().matches("[A-Za-z0-9_-]{1,64}") || order.amountCents() <= 0
            || blank(order.recipientAccount(), 512) || blank(order.recipientName(), 128) || blank(order.remark(), 200)) {
            throw new ServiceException("模拟出款请求不完整");
        }
        return registry.requireMockPayout(order.profileId(), provider);
    }

    private PayoutResult checkedResult(Provider provider, PayoutOrder order, MockPayoutFact fact) {
        var profile = registry.requireMockPayout(order.profileId(), provider);
        if (fact == null || !Objects.equals(fact.getChannelProfileId(), order.profileId())
            || !Objects.equals(fact.getRequestNo(), order.requestNo()) || !provider.name().equals(fact.getProvider())
            || !Objects.equals(fact.getAmountCents(), order.amountCents())
            || !Objects.equals(fact.getMerchantIdSnapshot(), profile.getMerchantId())
            || !Objects.equals(fact.getAppIdSnapshot(), profile.getAppId())
            || !canonical(provider, order).equals(crypto.decrypt(fact.getRequestCiphertext(), context(provider, order)))) {
            throw new ServiceException("原模拟出款请求与本次参数不一致");
        }
        return result(fact);
    }

    private PayoutResult result(MockPayoutFact fact) {
        PayoutState state;
        try { state = PayoutState.valueOf(fact.getStatus()); }
        catch (RuntimeException error) { throw new ServiceException("模拟渠道事实无效"); }
        if (state == PayoutState.NOT_FOUND || fact.getChannelTransferNo() == null || !fact.getChannelTransferNo().startsWith("MOCK_")) {
            throw new ServiceException("模拟渠道事实不完整");
        }
        // 不生成假微信 package；模拟确认通过有权限的测试控制接口推进。
        return new PayoutResult(state, fact.getChannelTransferNo(), null, null, fact.getErrorCode());
    }

    private void save(MockPayoutFact fact, PayoutState state, String actor) {
        fact.setStatus(state.name()); fact.setUpdatedBy(actor); fact.setUpdateTime(LocalDateTime.now());
        fact.setErrorCode(state == PayoutState.FAILED ? "MOCK_FAILED" : state == PayoutState.UNKNOWN ? "MOCK_RESULT_UNKNOWN" : null);
        // updateById 默认忽略 null，明确清除旧错误防止 UNKNOWN 提示残留。
        if (facts.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<MockPayoutFact>()
            .eq(MockPayoutFact::getId, fact.getId()).set(MockPayoutFact::getStatus, fact.getStatus())
            .set(MockPayoutFact::getUpdatedBy, actor).set(MockPayoutFact::getUpdateTime, fact.getUpdateTime())
            .set(MockPayoutFact::getErrorCode, fact.getErrorCode())) != 1) throw new ServiceException("模拟渠道结果保存失败");
    }

    private String canonical(Provider provider, PayoutOrder order) {
        try { return json.writeValueAsString(List.of(provider.name(), order.profileId(), order.requestNo(), order.amountCents(),
            order.recipientAccount(), order.recipientName(), order.remark())); }
        catch (JsonProcessingException error) { throw new ServiceException("模拟请求快照保存失败"); }
    }
    private String context(Provider provider, PayoutOrder order) { return "mock-payout|" + provider.name() + "|" + order.profileId() + "|" + order.requestNo(); }
    private boolean blank(String value, int limit) { return value == null || value.isBlank() || value.length() > limit; }
}
