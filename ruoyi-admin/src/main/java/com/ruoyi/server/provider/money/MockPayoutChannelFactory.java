package com.ruoyi.server.provider.money;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.config.MoneyGatewayProperties.Provider;
import com.ruoyi.server.provider.money.MoneyChannel.*;
import com.ruoyi.server.service.MockPayoutService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 私有适配器不加入真实 MoneyChannel 列表，防止同一 provider 误路由。 */
@Component
@RequiredArgsConstructor
public class MockPayoutChannelFactory {
    private final MoneyConfigurationRegistry registry;
    private final MockPayoutService service;

    public MoneyChannel channel(String profileId, Provider provider) {
        registry.requireMockPayout(profileId, provider);
        return new MoneyChannel() {
            public Provider provider() { return provider; }
            public PaymentLaunch createPayment(PaymentOrder order) { throw unsupported(); }
            public PaymentResult queryPayment(PaymentOrder order) { throw unsupported(); }
            public void closePayment(PaymentOrder order) { throw unsupported(); }
            public RefundResult refund(RefundOrder order) { throw unsupported(); }
            public RefundResult queryRefund(RefundOrder order) { throw unsupported(); }
            public PayoutResult transfer(PayoutOrder order) { check(order); return service.transfer(provider, order); }
            public PayoutResult queryTransfer(PayoutOrder order) { check(order); return service.query(provider, order); }
            public PayoutResult closeTransfer(PayoutOrder order) { check(order); return service.close(provider, order); }
            private void check(PayoutOrder order) {
                registry.requireMockPayout(profileId, provider);
                if (order == null || !profileId.equals(order.profileId())) throw new ServiceException("模拟出款配置不一致");
            }
            private ServiceException unsupported() { return new ServiceException("独立模拟出款适配器不处理收款退款"); }
        };
    }
}
