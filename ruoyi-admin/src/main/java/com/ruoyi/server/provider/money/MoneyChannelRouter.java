package com.ruoyi.server.provider.money;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.config.MoneyGatewayProperties.*;
import com.ruoyi.server.entity.domain.PaymentTransaction;
import com.ruoyi.server.entity.domain.PayoutTransaction;
import com.ruoyi.server.enums.PaymentMethod;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 统一选择配置；页面能力只反映本进程是否具备调用条件，不代替商户实际签约状态。 */
@Component
@RequiredArgsConstructor
public class MoneyChannelRouter {
    private final MoneyConfigurationRegistry registry;
    private final List<MoneyChannel> channels;
    private final MockPayoutChannelFactory mockPayouts;

    public record Selection(String profileId, Provider provider, Mode mode, String merchantId, String appId) {
        public String environment() {
            if (mode == Mode.MOCK) return "mock";
            return provider.name().toLowerCase(java.util.Locale.ROOT) + (mode == Mode.SANDBOX ? "_sandbox" : "_prod");
        }
    }
    public record Capability(String paymentMethod, boolean available, String environment, String reason) { }

    public Selection select(PaymentMethod method, MoneyConfigurationRegistry.Purpose purpose) {
        Provider provider = provider(method);
        MerchantProfile profile = registry.requireActive(provider, purpose);
        if (profile.getMode() == Mode.MOCK && purpose == MoneyConfigurationRegistry.Purpose.PAYOUT) registry.requireMockPayout(registry.activeProfileId(provider, purpose), provider);
        if (profile.getMode() != Mode.MOCK) channel(provider);
        return new Selection(registry.activeProfileId(provider, purpose), provider, profile.getMode(), profile.getMerchantId(), profile.getAppId());
    }

    public List<Capability> paymentCapabilities() {
        List<Capability> result = new ArrayList<>();
        for (PaymentMethod method : PaymentMethod.values()) {
            try {
                Selection selection = select(method, MoneyConfigurationRegistry.Purpose.PAYMENT);
                result.add(new Capability(method.getCode(), true, selection.environment(), null));
            } catch (ServiceException ex) {
                result.add(new Capability(method.getCode(), false, null,
                    method == PaymentMethod.BANK_CARD ? "银行卡支付暂未开放" : "支付渠道暂未开放"));
            }
        }
        return result;
    }

    public void snapshot(PaymentTransaction transaction, Selection selection) {
        transaction.setChannelProfileId(selection.profileId());
        transaction.setMerchantIdSnapshot(selection.merchantId());
        transaction.setAppIdSnapshot(selection.appId());
        transaction.setPaymentEnvironment(selection.environment());
    }

    public MerchantProfile requireSnapshot(PaymentTransaction transaction) {
        Provider provider = provider(PaymentMethod.fromCode(transaction.getPaymentMethod()));
        MerchantProfile profile = registry.require(transaction.getChannelProfileId(), provider);
        Selection expected = new Selection(transaction.getChannelProfileId(), provider, profile.getMode(), profile.getMerchantId(), profile.getAppId());
        if (!Objects.equals(transaction.getMerchantIdSnapshot(), profile.getMerchantId())
            || !Objects.equals(transaction.getAppIdSnapshot(), profile.getAppId())
            || !Objects.equals(transaction.getPaymentEnvironment(), expected.environment())) {
            throw new ServiceException("历史交易商户配置发生变化，请恢复对应配置版本");
        }
        return profile;
    }

    public MoneyChannel channel(PaymentTransaction transaction) {
        MerchantProfile profile = requireSnapshot(transaction);
        if (profile.getMode() == Mode.MOCK) throw new ServiceException("模拟交易不能调用真实资金渠道");
        return channel(profile.getProvider());
    }

    public MerchantProfile requireSnapshot(PayoutTransaction transaction) {
        Provider provider;
        try { provider = Provider.valueOf(transaction.getProvider()); }
        catch (RuntimeException invalid) { throw new ServiceException("出款渠道快照无效"); }
        MerchantProfile profile = registry.require(transaction.getChannelProfileId(), provider);
        Selection expected = new Selection(transaction.getChannelProfileId(), provider, profile.getMode(), profile.getMerchantId(), profile.getAppId());
        if (!Objects.equals(transaction.getMerchantIdSnapshot(), profile.getMerchantId())
            || !Objects.equals(transaction.getAppIdSnapshot(), profile.getAppId())
            || !Objects.equals(transaction.getPaymentEnvironment(), expected.environment())) {
            throw new ServiceException("历史出款商户配置发生变化，请恢复对应配置版本");
        }
        return profile;
    }

    public MoneyChannel channel(PayoutTransaction transaction) {
        MerchantProfile profile = requireSnapshot(transaction);
        if (profile.getMode() == Mode.MOCK) return mockPayouts.channel(transaction.getChannelProfileId(), profile.getProvider());
        return channel(profile.getProvider());
    }

    private MoneyChannel channel(Provider provider) {
        return channels.stream().filter(channel -> channel.provider() == provider).findFirst()
            .orElseThrow(() -> new ServiceException("资金渠道适配器未配置"));
    }

    private Provider provider(PaymentMethod method) {
        return switch (method) {
            case ALIPAY -> Provider.ALIPAY;
            case WECHAT -> Provider.WECHAT;
            default -> throw new ServiceException("银行卡资金渠道尚未开放");
        };
    }
}
